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

package com.davils.kapi.mcp.protocol.server.internal

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.server.Outlet
import com.davils.kore.core.annotation.DavilsInternal
import io.modelcontextprotocol.kotlin.sdk.shared.AbstractTransport
import io.modelcontextprotocol.kotlin.sdk.shared.TransportSendOptions
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCMessage

internal class Wire(private val outlet: Outlet) : AbstractTransport() {
    override suspend fun start() = Unit

    override suspend fun send(message: JSONRPCMessage, options: TransportSendOptions?) {
        val sent = SdkMessages.of(message)
        val related = options?.relatedRequestId?.let(SdkMessages::idOf)
        outlet.send(message = sent, relatedTo = related ?: (sent as? Message.Answer)?.id)
    }

    override suspend fun close() {
        invokeOnCloseCallback()
    }

    suspend fun deliver(message: JSONRPCMessage) {
        _onMessage(message)
    }
}
