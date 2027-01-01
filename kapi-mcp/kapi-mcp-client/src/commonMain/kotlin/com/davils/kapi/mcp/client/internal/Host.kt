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

import com.davils.kapi.mcp.client.ConnectionMode
import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.ServerDetails
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.protocol.client.ClientProfile
import com.davils.kapi.mcp.protocol.client.Desk
import com.davils.kapi.mcp.protocol.client.NegotiationMode
import com.davils.kapi.mcp.protocol.client.ServerIntroduction
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.core.json.LogJson
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.map
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)
internal class Host(
    private val settings: ConnectionSettings,
    private val parts: HostParts,
    private val desk: Desk,
    private val carriers: () -> Carrier,
) {
    private val turn: Mutex = Mutex()

    private val current: AtomicReference<Opened?> = AtomicReference(null)

    private val settled: AtomicReference<NegotiationMode?> = AtomicReference(null)

    private val ending: Ending = Ending()

    val isClosed: Boolean get() = ending.isHere

    private val asked: NegotiationMode = when (settings.mode) {
        ConnectionMode.Automatic -> NegotiationMode.Automatic
        ConnectionMode.Stateless -> NegotiationMode.Stateless
        ConnectionMode.Handshake -> NegotiationMode.Handshake
    }

    suspend fun opened(): Outcome<Opened, Setback> {
        val open = held() ?: untilClosed { turn.withLock { held() ?: opening() } }
        return open ?: Outcome.Failure(Setback(RemoteFailure.Closed))
    }

    suspend fun <T : Any> untilClosed(question: suspend () -> T): T? = ending.orNull(question)

    fun lose(talk: Talk) {
        val open = current.load()?.takeIf { found -> found.talk === talk } ?: return
        val isDropped = current.compareAndSet(expectedValue = open, newValue = null)
        if (isDropped) parts.events.emit { ConnectionEvent.Lost(settings.name) }
    }

    suspend fun close() {
        if (ending.come()) parts.events.emit { ConnectionEvent.Closed(settings.name) }
        drop()
    }

    private suspend fun drop() {
        val open = current.exchange(null) ?: return
        open.talk.close()
    }

    private fun held(): Outcome<Opened, Setback>? = current.load()?.let { open -> Outcome.Success(open) }

    private suspend fun opening(): Outcome<Opened, Setback> = when (val outcome = parts.gate.passing(::attempted)) {
        is Outcome.Success -> kept(outcome.value)
        is Outcome.Failure -> missed(outcome)
    }

    private fun missed(outcome: Outcome.Failure<Setback>): Outcome<Opened, Setback> {
        parts.events.emit { ConnectionEvent.NotOpened(settings.name, outcome.failure.failure) }
        return outcome
    }

    private suspend fun kept(opened: Opened): Outcome<Opened, Setback> {
        val version = opened.details.protocolVersion
        val isStateless = version == ProtocolVersions.STATELESS
        settled.store(NegotiationMode.Stateless.takeIf { isStateless } ?: NegotiationMode.Handshake)
        current.store(opened)
        if (isClosed) {
            withContext(NonCancellable) { drop() }
            return Outcome.Failure(Setback(RemoteFailure.Closed))
        }
        parts.events.emit { ConnectionEvent.Opened(server = settings.name, protocolVersion = version) }
        return Outcome.Success(opened)
    }

    private suspend fun attempted(): Outcome<Opened, Setback> {
        val mode = settled.exchange(null) ?: asked
        val talk = Talk(
            settings = settings,
            profile = profileOf(mode),
            desk = desk,
            carrier = carriers(),
            receipts = parts.receipts,
            lost = ::lose,
        )
        var isOpen = false
        try {
            val outcome = talk.open().map { introduction ->
                logging(talk, introduction)
                Opened(talk, detailsOf(introduction))
            }
            isOpen = outcome is Outcome.Success
            return outcome
        } finally {
            if (!isOpen) withContext(NonCancellable) { talk.close() }
        }
    }

    private suspend fun logging(talk: Talk, introduction: ServerIntroduction) {
        val level = settings.logLevel?.takeIf { "logging" in introduction.capabilities } ?: return
        if (introduction.version == ProtocolVersions.STATELESS) return
        val _ = talk.ask(
            Question(
                method = MethodNames.SET_LOG_LEVEL,
                params = LogJson.asking(level),
                timeout = settings.timeout,
            ),
        )
    }

    private suspend fun detailsOf(introduction: ServerIntroduction): ServerDetails = ServerDetails(
        protocolVersion = introduction.version,
        name = introduction.server?.name,
        title = introduction.server?.title,
        version = introduction.server?.version,
        instructions = introduction.instructions?.let { text -> parts.guard.instructions(text) },
        capabilities = introduction.capabilities,
    )

    private fun profileOf(mode: NegotiationMode): ClientProfile = ClientProfile(
        client = Party(name = settings.clientName, version = settings.clientVersion, title = settings.clientTitle),
        capabilities = Abilities.stateless(settings),
        mode = mode,
        probeTimeout = settings.probeTimeout,
        openTimeout = settings.openTimeout,
        handshakeCapabilities = Abilities.handshake(settings),
    )
}
