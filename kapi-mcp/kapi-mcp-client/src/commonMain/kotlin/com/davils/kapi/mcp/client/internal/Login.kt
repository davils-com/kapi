/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.client.event.StoreKind
import com.davils.kapi.mcp.client.login.LoginSettings
import com.davils.kapi.mcp.client.login.SavedLogin
import com.davils.kapi.runtime.core.security.RefreshingTokenSource
import com.davils.kapi.runtime.core.security.Secret
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

@OptIn(ExperimentalAtomicApi::class)
internal class Login(
    private val settings: ConnectionSettings,
    private val login: LoginSettings,
    private val attempts: LoginAttempts,
    private val events: Emitter<ConnectionEvent>,
    private val changed: () -> Unit,
) : RefreshingTokenSource {
    private val turn: Mutex = Mutex()

    private val restoring: Mutex = Mutex()

    private val session: AtomicReference<LoginSession?> = AtomicReference(null)

    private val saved: AtomicReference<SavedLogin?> = AtomicReference(null)

    private val count: AtomicInt = AtomicInt(0)

    private var isRestored: Boolean = false

    val turns: Int get() = count.load()

    val maxAttempts: Int = login.maxAttempts

    override suspend fun token(): Secret? {
        restore()
        val held = session.load() ?: return null
        val token = held.token()
        keep(held)
        return token
    }

    override suspend fun refresh(rejected: Secret?): Boolean {
        val held = session.load()?.takeIf(LoginSession::isQuiet) ?: return false
        val isRefreshed = held.tokens.refresh(rejected)
        keep(held)
        return isRefreshed
    }

    suspend fun isMet(challenge: Challenge, seen: Int): Boolean = turn.withLock {
        turns != seen || isEntered(challenge)
    }

    suspend fun leave(): Boolean = turn.withLock {
        restore()
        val held = session.exchange(null) ?: return@withLock false
        val _ = attempted { held.tokens.revoke() }
        saved.store(null)
        stored { login.store?.forget(settings.name) }
        begin()
        true
    }

    private suspend fun isEntered(challenge: Challenge): Boolean {
        val known = saved.load()
        val held = known?.scopes.orEmpty()
        val scopes = held.takeIf { challenge.isWidening }.orEmpty()
        return when (val entered = attempts.enter(challenge, scopes, known)) {
            is Outcome.Success -> {
                session.store(entered.value)
                keep(entered.value)
                begin()
                events.emit { ConnectionEvent.LoggedIn(server = settings.name, issuer = entered.value.origin.issuer) }
                true
            }

            is Outcome.Failure -> {
                events.emit { ConnectionEvent.LoginFailed(settings.name, entered.failure) }
                false
            }
        }
    }

    private fun begin() {
        val _ = count.incrementAndFetch()
        changed()
    }

    private suspend fun restore() {
        restoring.withLock {
            if (isRestored) return@withLock
            isRestored = true
            val found = stored { login.store?.load(settings.name) }?.takeIf(attempts::isOurs) ?: return@withLock
            saved.store(found)
            session.store(attempts.resumed(found))
        }
    }

    private suspend fun keep(held: LoginSession) {
        val origin = held.origin
        val login = SavedLogin(
            address = origin.address,
            resource = origin.resource,
            issuer = origin.issuer,
            client = origin.client,
            refreshToken = held.refreshToken,
            scopes = origin.scopes,
        )
        val isNew = session.load() === held && saved.exchange(login) != login
        if (isNew) stored { this.login.store?.save(settings.name, login) }
    }

    private suspend fun <T : Any> stored(action: suspend () -> T?): T? {
        val outcome = attempted { action() }
        outcome.exceptionOrNull()?.let { failure ->
            events.emit { ConnectionEvent.StoreFailed(settings.name, StoreKind.Logins, FailureTypes.of(failure)) }
        }
        return outcome.getOrNull()
    }
}
