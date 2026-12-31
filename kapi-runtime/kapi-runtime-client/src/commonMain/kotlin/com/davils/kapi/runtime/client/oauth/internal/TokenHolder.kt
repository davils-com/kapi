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

package com.davils.kapi.runtime.client.oauth.internal

import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.OAuthEvent
import com.davils.kapi.runtime.client.oauth.Revocation
import com.davils.kapi.runtime.core.security.Secret
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val TOKEN_TYPE: String = "token type"

private val shortWait: Duration = 1.seconds

internal class TokenHolder(private val parts: OAuthParts) {
    private val settings = parts.settings

    private val state: Mutex = Mutex()

    private val turn: Mutex = Mutex()

    private val requests: SharedRequest<HeldToken> = SharedRequest(parts.scope)

    private val revocations: SharedRequest<Revocation> = SharedRequest(parts.scope)

    private val backoff: Backoff = Backoff(settings.timeSource)

    private val mutableGrant: MutableStateFlow<Grant> = MutableStateFlow(settings.grant)

    private var held: HeldToken? = null

    private var granted: Set<String>? = null

    private var asked: Set<String> = settings.scopes

    val grant: StateFlow<Grant> = mutableGrant.asStateFlow()

    suspend fun token(pair: ExchangePair?): Secret? {
        val found = fresh() ?: renewed(pair)
        return found?.access
    }

    suspend fun held(): Secret? = fresh()?.access

    suspend fun refresh(rejected: Secret?, pair: ExchangePair?): Boolean {
        state.withLock { held = held?.takeIf { found -> found.access != rejected } }
        val fresh = token(pair)
        return fresh != null && fresh != rejected
    }

    suspend fun widen(scopes: Set<String>, pair: ExchangePair?): Boolean {
        val kept = state.withLock { widened(scopes) }
        val isWider = token(pair) != null
        if (!isWider) state.withLock { restore(kept) }
        return isWider
    }

    private fun widened(scopes: Set<String>): Kept {
        val kept = Kept(token = held, granted = granted, asked = asked, grant = mutableGrant.value)
        asked = asked + scopes
        held = null
        granted = null
        mutableGrant.value = settings.grant
        return kept
    }

    private fun restore(kept: Kept) {
        held = held ?: kept.token?.takeIf(HeldToken::isValid)
        granted = granted ?: kept.granted
        asked = kept.asked
        if (mutableGrant.value == settings.grant) mutableGrant.value = kept.grant
    }

    suspend fun scopes(): Set<String> = state.withLock { granted?.takeIf { held != null } }.orEmpty()

    suspend fun revoke(): Revocation {
        val revocation = revocations.join { _ -> turn.withLock { revoked() } }
        return revocation ?: Revocation.Failed
    }

    private suspend fun fresh(): HeldToken? = state.withLock { held?.takeIf(HeldToken::isFresh) }

    private suspend fun valid(): HeldToken? = state.withLock { held?.takeIf(HeldToken::isValid) }

    private suspend fun renewed(pair: ExchangePair?): HeldToken? {
        val still = valid()
        val isPausing = state.withLock { backoff.isPausing(isHolding = still != null) }
        val patience = shortWait.takeIf { still != null } ?: Duration.INFINITE
        val renewed = withTimeoutOrNull(patience.takeUnless { isPausing } ?: Duration.ZERO) {
            requests.join { attendance -> fetched(pair, attendance) }
        }
        return renewed ?: valid()
    }

    private suspend fun fetched(pair: ExchangePair?, attendance: Attendance): HeldToken? {
        val quiet = turn.withLock { fresh()?.let(::Fetched) ?: quietly(pair, attendance) }
        val fetched = quiet ?: obtained(grant = mutableGrant.value, pair = pair, attendance = attendance)
        return fetched.token
    }

    private suspend fun quietly(pair: ExchangePair?, attendance: Attendance): Fetched? {
        val current = mutableGrant.value
        val isInteractive = current is Grant.AuthorizationCode || current is Grant.DeviceCode
        if (isInteractive) return null
        return obtained(grant = current, pair = pair, attendance = attendance)
    }

    private suspend fun obtained(grant: Grant, pair: ExchangePair?, attendance: Attendance): Fetched {
        val asking = Asking(grant = grant, pair = pair, granted = granted, attendance = attendance, scopes = asked)
        val answer = parts.grants.obtain(asking)
        return state.withLock {
            when (answer) {
                is Answer.Given -> adopted(grant, answer.response)
                is Answer.Refused -> refused(grant, answer)
            }
        }
    }

    private fun adopted(grant: Grant, response: TokenResponse): Fetched {
        response.refreshToken?.let { rotated -> mutableGrant.value = Grant.RefreshToken(rotated) }
        val token = parts.endpoint.held(response) ?: return refused(grant, Answer.Refused(TOKEN_TYPE))
        held = token
        granted = response.scopes ?: granted.takeIf { grant is Grant.RefreshToken } ?: asked
        backoff.ended()
        parts.events.emit { OAuthEvent.Granted(clientId = settings.clientId, grant = grant.name) }
        return Fetched(token)
    }

    private fun refused(grant: Grant, answer: Answer.Refused): Fetched {
        val reason = listOfNotNull(answer.reason, answer.error).joinToString(" ")
        parts.events.emit { OAuthEvent.Refused(clientId = settings.clientId, grant = grant.name, reason = reason) }
        held = held?.takeIf(HeldToken::isValid)
        backoff.failed(answer.isPassing)
        val isFallingBack = answer.isFinal && grant is Grant.RefreshToken && settings.grant !is Grant.RefreshToken
        if (isFallingBack) restart(grant)
        return Fetched(null)
    }

    private suspend fun revoked(): Revocation {
        val token = state.withLock { held }
        val current = mutableGrant.value
        val refresh = (current as? Grant.RefreshToken)?.token
        val revocation = parts.revoker.revoke(refresh = refresh, access = token?.access)
        if (revocation == Revocation.Revoked) {
            state.withLock {
                held = held.takeIf { found -> found !== token }
                restart(current)
            }
        }
        parts.events.emit { OAuthEvent.Revoked(settings.clientId, revocation) }
        return revocation
    }

    private data class Kept(val token: HeldToken?, val granted: Set<String>?, val asked: Set<String>, val grant: Grant)

    private fun restart(from: Grant) {
        val isRestarted = mutableGrant.compareAndSet(expect = from, update = settings.grant)
        granted = granted.takeUnless { isRestarted && held == null }
    }
}
