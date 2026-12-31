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

package com.davils.kapi.mcp.protocol.client

import com.davils.kapi.mcp.core.call.ProgressSink
import com.davils.kapi.mcp.protocol.client.internal.Handshakes
import com.davils.kapi.mcp.protocol.client.internal.Link
import com.davils.kapi.mcp.protocol.client.internal.SdkClients
import com.davils.kapi.mcp.protocol.client.internal.Wire
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.core.SdkLogging
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.modelcontextprotocol.kotlin.sdk.client.VersionNegotiationMode
import kotlinx.serialization.json.JsonObject
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration

/**
 * One conversation with a server of the Model Context Protocol, which the official SDK holds: it settles the version,
 * counts the requests, matches the answers and tells the server what is no longer needed. Parameters and results pass
 * as they are.
 *
 * It starts nothing by itself and is safe to use from several coroutines at once.
 *
 * @param F why a message does not arrive.
 * @param profile what the client is and how it opens the conversation.
 * @param desk takes what the server asks for and reports by itself.
 * @param outlet takes the messages to the server.
 * @param context where the desk runs, besides the context of who [receives][receive].
 * @since 2.3.0
 */
@OptIn(ExperimentalAtomicApi::class)
@DavilsInternal
public class Conversation<F : Any>(
    private val profile: ClientProfile,
    desk: Desk,
    private val outlet: Outlet<F>,
    context: CoroutineContext = EmptyCoroutineContext,
) {
    private val clients: SdkClients
    private val link: AtomicReference<Link<F>?> = AtomicReference(null)

    init {
        SdkLogging.silence()
        clients = SdkClients(profile, desk, context)
    }

    /**
     * The version both sides speak, or `null` before it is settled.
     *
     * @since 2.3.0
     */
    public val version: String? get() = link.load()?.version

    /**
     * Opens the conversation. Everything the server sends meanwhile has to be [received][receive].
     *
     * @return how the server introduces itself, or why the conversation is not open.
     * @since 2.3.0
     */
    public suspend fun open(): Outcome<ServerIntroduction, AskFailure<F>> = when (profile.mode) {
        NegotiationMode.Automatic -> negotiated()
        NegotiationMode.Stateless -> stateless()
        NegotiationMode.Handshake -> handshake()
    }

    /**
     * Asks the server.
     *
     * @param method the method.
     * @param params its parameters.
     * @param timeout how long the server may take.
     * @param progress takes how far the server is, or `null` if nobody wants to know.
     * @return the result as the server wrote it, or why there is none.
     * @since 2.3.0
     */
    public suspend fun ask(
        method: String,
        params: JsonObject,
        timeout: Duration,
        progress: ProgressSink? = null,
    ): Outcome<JsonObject, AskFailure<F>> {
        val open = link.load() ?: return Outcome.Failure(AskFailure.Closed)
        return open.ask(method = method, params = params, timeout = timeout, progress = progress)
    }

    /**
     * Takes a message of the server.
     *
     * @param message the message.
     * @since 2.3.0
     */
    public suspend fun receive(message: Message) {
        link.load()?.receive(message)
    }

    /**
     * Ends the conversation. Every open question fails with [AskFailure.Closed].
     *
     * @since 2.3.0
     */
    public suspend fun close() {
        link.exchange(null)?.close()
    }

    private suspend fun negotiated(): Outcome<ServerIntroduction, AskFailure<F>> = when (val first = stateless()) {
        is Outcome.Success -> first
        is Outcome.Failure -> retried(first)
    }

    private suspend fun retried(first: Outcome.Failure<AskFailure<F>>): Outcome<ServerIntroduction, AskFailure<F>> {
        if (!Handshakes.isDue(first.failure, outlet)) return first
        return handshake()
    }

    private suspend fun stateless(): Outcome<ServerIntroduction, AskFailure<F>> =
        opened(VersionNegotiationMode.Pin(ProtocolVersions.STATELESS), profile.probeTimeout)

    private suspend fun handshake(): Outcome<ServerIntroduction, AskFailure<F>> =
        opened(VersionNegotiationMode.Legacy, profile.openTimeout)

    private suspend fun opened(
        mode: VersionNegotiationMode,
        timeout: Duration,
    ): Outcome<ServerIntroduction, AskFailure<F>> {
        val next = Link(clients.of(mode), Wire(outlet))
        link.store(next)
        return next.open(timeout)
    }
}
