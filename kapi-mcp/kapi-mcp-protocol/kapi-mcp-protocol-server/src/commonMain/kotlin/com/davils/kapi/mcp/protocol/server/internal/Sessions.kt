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

import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.core.json.ExactNumbers
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.server.Introduction
import com.davils.kapi.mcp.protocol.server.Outlet
import com.davils.kapi.mcp.protocol.server.Service
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.ServerSession
import io.modelcontextprotocol.kotlin.sdk.types.GetTaskPayloadResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCRequest
import io.modelcontextprotocol.kotlin.sdk.types.McpException
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.Method
import io.modelcontextprotocol.kotlin.sdk.types.RequestResult
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.CoroutineContext

internal class Sessions(private val service: Service, private val outlet: Outlet) {
    fun of(introduction: Introduction, context: CoroutineContext): ServerSession {
        val discovery = GetTaskPayloadResult(DiscoveryJson.of(introduction))
        val session = ServerSession(
            serverInfo = partyOf(introduction.server),
            options = ServerOptions(
                capabilities = capabilitiesOf(introduction.capabilities),
                handlerCoroutineContext = context,
            ),
            instructions = introduction.instructions,
        )
        session.removeRequestHandler(Method.Defined.LoggingSetLevel)
        session.fallbackRequestHandler = { request, extra ->
            val client = SdkClientLine(session, extra, outlet)
            val isDiscovery = request.method == MethodNames.DISCOVER && client.version == ProtocolVersions.STATELESS
            discovery.takeIf { isDiscovery } ?: answered(request, client)
        }
        return session
    }

    private suspend fun answered(request: JSONRPCRequest, client: SdkClientLine): RequestResult {
        val message = SdkMessages.of(request) as Message.Request
        val served = attempted { service.serve(message, client) }
        return when (val outcome = served.getOrElse { Outcome.Failure(ProtocolFailure.INTERNAL) }) {
            is Outcome.Success -> {
                GetTaskPayloadResult(ExactNumbers.of(outcome.value))
            }

            is Outcome.Failure -> {
                throw McpException(
                    outcome.failure.code,
                    outcome.failure.message,
                    outcome.failure.data,
                )
            }
        }
    }

    private fun partyOf(server: Party): Implementation =
        McpJson.decodeFromJsonElement(Implementation.serializer(), server.toJson())

    private fun capabilitiesOf(capabilities: JsonObject): ServerCapabilities =
        McpJson.decodeFromJsonElement(ServerCapabilities.serializer(), capabilities)
}
