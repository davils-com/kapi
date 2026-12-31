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

package com.davils.kapi.mcp.protocol.server

import com.davils.kapi.mcp.protocol.core.SdkLogging
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.server.internal.Aliases
import com.davils.kapi.mcp.protocol.server.internal.SdkMessages
import com.davils.kapi.mcp.protocol.server.internal.Sessions
import com.davils.kapi.mcp.protocol.server.internal.Wire
import com.davils.kore.core.annotation.DavilsInternal
import io.modelcontextprotocol.kotlin.sdk.server.ServerSession
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * One conversation of a server with a client, held by the official SDK of the Model Context Protocol.
 *
 * The SDK keeps the handshake, `ping`, the requests under way and what cancels them; every other request goes to
 * [Service] as it arrived. What the SDK knows nothing about is up to the caller: that a message is one, that its size
 * is bounded, that two requests under way have different ids and that nothing but the handshake comes first.
 *
 * @param introduction what the server says about itself.
 * @param service serves the requests.
 * @param outlet takes what the conversation sends.
 * @param context what the requests run in, such as a dispatcher.
 * @since 2.3.0
 */
@DavilsInternal
public class Conversation(
    introduction: Introduction,
    service: Service,
    outlet: Outlet,
    context: CoroutineContext = EmptyCoroutineContext,
) {
    private val wire: Wire
    private val session: ServerSession

    init {
        SdkLogging.silence()
        wire = Wire(outlet)
        session = Sessions(service, outlet).of(introduction, context)
    }

    /**
     * The version the handshake agreed on, or `null` before it and in the version without one.
     *
     * @since 2.3.0
     */
    public val version: String? get() = session.protocolVersion

    /**
     * Starts the conversation.
     *
     * @since 2.3.0
     */
    public suspend fun open() {
        session.connect(wire)
    }

    /**
     * Takes a message of the client and returns as soon as it is under way.
     *
     * @param message the message.
     * @since 2.3.0
     */
    public suspend fun receive(message: Message) {
        wire.deliver(SdkMessages.of(Aliases.hiding(message)))
    }

    /**
     * Ends the conversation and cancels every request under way.
     *
     * @since 2.3.0
     */
    public suspend fun close() {
        session.close()
    }
}
