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
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.kapi.mcp.protocol.server.ClientLine
import com.davils.kapi.mcp.protocol.server.Outlet
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import io.modelcontextprotocol.kotlin.sdk.server.ServerSession
import io.modelcontextprotocol.kotlin.sdk.shared.RequestHandlerExtra
import io.modelcontextprotocol.kotlin.sdk.shared.RequestOptions
import io.modelcontextprotocol.kotlin.sdk.types.ClientCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.CreateMessageRequest
import io.modelcontextprotocol.kotlin.sdk.types.CreateMessageRequestParams
import io.modelcontextprotocol.kotlin.sdk.types.ElicitRequest
import io.modelcontextprotocol.kotlin.sdk.types.ElicitRequestParams
import io.modelcontextprotocol.kotlin.sdk.types.ListRootsRequest
import io.modelcontextprotocol.kotlin.sdk.types.McpException
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.Request
import io.modelcontextprotocol.kotlin.sdk.types.RequestResult
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration

internal class SdkClientLine(
    session: ServerSession,
    private val extra: RequestHandlerExtra,
    private val outlet: Outlet,
) : ClientLine {
    override val client: Party? = (extra.clientInfo ?: session.clientVersion)?.let { found ->
        Party(name = found.name, version = found.version, title = found.title)
    }

    override val capabilities: JsonObject = json(extra.clientCapabilities)

    override val version: String = extra.protocolVersion

    override suspend fun notify(method: String, params: JsonObject) {
        outlet.send(Message.Notification(method, params), SdkMessages.idOf(extra.requestId))
    }

    override suspend fun ask(question: InputQuestion, timeout: Duration): Outcome<JsonObject, ProtocolFailure> {
        val asked = attempted {
            val request = requests.getValue(question.method)(question.params)
            extra.sendRequest<RequestResult>(request, RequestOptions(timeout = timeout))
        }
        return asked.fold(
            onSuccess = { result -> Outcome.Success(SdkMessages.resultOf(result)) },
            onFailure = { failure -> Outcome.Failure(failureOf(failure)) },
        )
    }

    private fun failureOf(failure: Throwable): ProtocolFailure {
        val refused = failure as? McpException ?: return ProtocolFailure.INTERNAL
        return ProtocolFailure(refused.code, refused.message.orEmpty(), refused.data)
    }

    private fun json(capabilities: ClientCapabilities): JsonObject =
        McpJson.encodeToJsonElement(ClientCapabilities.serializer(), capabilities) as JsonObject

    private companion object {
        val requests: Map<String, (JsonObject) -> Request> = mapOf(
            MethodNames.ELICIT to { params ->
                ElicitRequest(McpJson.decodeFromJsonElement(ElicitRequestParams.serializer(), params))
            },
            MethodNames.SAMPLE to { params ->
                CreateMessageRequest(McpJson.decodeFromJsonElement(CreateMessageRequestParams.serializer(), params))
            },
            MethodNames.LIST_ROOTS to { _ -> ListRootsRequest() },
        )
    }
}
