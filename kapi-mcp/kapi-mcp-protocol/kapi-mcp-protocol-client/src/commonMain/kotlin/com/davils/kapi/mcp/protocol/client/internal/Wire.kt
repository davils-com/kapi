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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.protocol.client.internal

import com.davils.kapi.mcp.protocol.client.Outlet
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kore.core.annotation.DavilsInternal
import io.modelcontextprotocol.kotlin.sdk.shared.AbstractTransport
import io.modelcontextprotocol.kotlin.sdk.shared.TransportSendOptions
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCMessage
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

internal class Wire<F : Any>(private val outlet: Outlet<F>) : AbstractTransport() {
    private val methods: Shelf<String> = Shelf()
    private val failures: Shelf<F> = Shelf()

    override suspend fun start() = Unit

    override suspend fun send(message: JSONRPCMessage, options: TransportSendOptions?) {
        when (val sent = SdkMessages.of(message)) {
            is Message.Request -> send(opened(sent), sent.id)
            is Message.Answer, is Message.Notification -> send(sent, JsonNull)
        }
    }

    override suspend fun close() {
        invokeOnCloseCallback()
    }

    suspend fun deliver(message: Message) {
        val method = (message as? Message.Answer)?.let { answer -> methods.take(answer.id) }
        _onMessage(SdkMessages.of(message, method))
    }

    fun take(undelivered: UndeliveredException): F? = failures.take(undelivered.id)

    private suspend fun send(message: Message, id: JsonPrimitive) {
        val failure = outlet.send(message) ?: return
        failures.put(id, failure)
        throw UndeliveredException(id)
    }

    private fun opened(request: Message.Request): Message.Request {
        val asked = Envelope.unwrappedOrNull(request)
        if (asked != null) return asked
        methods.put(request.id, request.method)
        return request
    }
}
