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

import com.davils.kapi.mcp.protocol.client.ClientProfile
import com.davils.kapi.mcp.protocol.client.Desk
import com.davils.kapi.mcp.protocol.core.json.ExactNumbers
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import io.modelcontextprotocol.kotlin.sdk.ExperimentalMcpApi
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.ClientOptions
import io.modelcontextprotocol.kotlin.sdk.client.VersionNegotiationMode
import io.modelcontextprotocol.kotlin.sdk.types.ClientCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.GetTaskPayloadResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCRequest
import io.modelcontextprotocol.kotlin.sdk.types.McpException
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.Method
import io.modelcontextprotocol.kotlin.sdk.types.RequestResult
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.CoroutineContext

internal class SdkClients(profile: ClientProfile, private val desk: Desk, private val context: CoroutineContext) {
    private val party: Implementation =
        McpJson.decodeFromJsonElement(Implementation.serializer(), profile.client.toJson())
    private val stateless: ClientCapabilities = capabilitiesOf(profile.capabilities)

    private val handshake: ClientCapabilities = capabilitiesOf(profile.handshakeCapabilities)

    @OptIn(ExperimentalMcpApi::class)
    fun of(mode: VersionNegotiationMode): Client {
        val options = ClientOptions(
            capabilities = handshake.takeIf { mode is VersionNegotiationMode.Legacy } ?: stateless,
            handlerCoroutineContext = context,
            versionNegotiation = mode,
        )
        val client = Client(party, options)
        client.removeRequestHandler(Method.Defined.RootsList)
        client.fallbackRequestHandler = { request, _ -> answered(request) }
        client.fallbackNotificationHandler = { notification ->
            desk.heed(SdkMessages.of(notification) as Message.Notification)
        }
        return client
    }

    private fun capabilitiesOf(written: JsonObject): ClientCapabilities =
        McpJson.decodeFromJsonElement(ClientCapabilities.serializer(), written)

    private suspend fun answered(request: JSONRPCRequest): RequestResult {
        val answered = attempted { desk.answer(SdkMessages.of(request) as Message.Request) }
        return when (val outcome = answered.getOrElse { Outcome.Failure(ProtocolFailure.INTERNAL) }) {
            is Outcome.Success -> GetTaskPayloadResult(ExactNumbers.of(outcome.value))
            is Outcome.Failure -> throw exceptionOf(outcome.failure)
        }
    }

    private fun exceptionOf(failure: ProtocolFailure): McpException =
        McpException(failure.code, failure.message, failure.data)
}
