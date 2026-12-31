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

import com.davils.kapi.mcp.protocol.core.MethodAliases
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.modelcontextprotocol.kotlin.sdk.types.GetTaskPayloadResult
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCEmptyMessage
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCError
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCMessage
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCNotification
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCRequest
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCResponse
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.RPCError
import io.modelcontextprotocol.kotlin.sdk.types.RequestId
import io.modelcontextprotocol.kotlin.sdk.types.RequestResult
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.long

internal object SdkMessages {
    private val EMPTY: JsonObject = JsonObject(emptyMap())

    fun of(message: Message): JSONRPCMessage = when (message) {
        is Message.Request -> JSONRPCRequest(idOf(message.id), MethodAliases.aliasOf(message.method), message.params)
        is Message.Notification -> JSONRPCNotification(message.method, message.params)
        is Message.Answer -> answerOf(message)
    }

    fun of(message: JSONRPCMessage): Message = when (message) {
        is JSONRPCRequest -> {
            Message.Request(idOf(message.id), MethodAliases.methodOf(message.method), objectOf(message.params))
        }

        is JSONRPCNotification -> {
            Message.Notification(message.method, objectOf(message.params))
        }

        is JSONRPCResponse -> {
            Message.Answer(idOf(message.id), Outcome.Success(resultOf(message.result)))
        }

        is JSONRPCError -> {
            Message.Answer(
                message.id?.let(::idOf) ?: JsonNull,
                Outcome.Failure(failureOf(message.error)),
            )
        }

        JSONRPCEmptyMessage -> {
            error("The SDK sent an empty message")
        }
    }

    fun idOf(id: RequestId): JsonPrimitive = when (id) {
        is RequestId.NumberId -> JsonPrimitive(id.value)
        is RequestId.StringId -> JsonPrimitive(id.value)
    }

    private fun idOf(id: JsonPrimitive): RequestId =
        RequestId.StringId(id.content).takeIf { id.isString } ?: RequestId.NumberId(id.long)

    private fun answerOf(answer: Message.Answer): JSONRPCMessage = when (val outcome = answer.outcome) {
        is Outcome.Success -> {
            JSONRPCResponse(idOf(answer.id), GetTaskPayloadResult(outcome.value))
        }

        is Outcome.Failure -> {
            JSONRPCError(
                id = answer.id.takeUnless { id -> id is JsonNull }?.let(::idOf),
                error = RPCError(outcome.failure.code, outcome.failure.message, outcome.failure.data),
            )
        }
    }

    fun resultOf(result: RequestResult): JsonObject = (result as? GetTaskPayloadResult)?.json
        ?: McpJson.encodeToJsonElement(RequestResult.serializer(), result) as JsonObject

    private fun failureOf(error: RPCError): ProtocolFailure = ProtocolFailure(error.code, error.message, error.data)

    private fun objectOf(params: JsonElement?): JsonObject = params as? JsonObject ?: EMPTY
}
