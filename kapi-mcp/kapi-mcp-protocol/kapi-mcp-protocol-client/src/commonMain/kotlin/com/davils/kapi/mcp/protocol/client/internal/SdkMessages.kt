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

import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.outcome.Outcome
import io.modelcontextprotocol.kotlin.sdk.ExperimentalMcpApi
import io.modelcontextprotocol.kotlin.sdk.types.DiscoverResult
import io.modelcontextprotocol.kotlin.sdk.types.GetTaskPayloadResult
import io.modelcontextprotocol.kotlin.sdk.types.InitializeResult
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCEmptyMessage
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCError
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCMessage
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCNotification
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCRequest
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCResponse
import io.modelcontextprotocol.kotlin.sdk.types.McpException
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.RPCError
import io.modelcontextprotocol.kotlin.sdk.types.RequestId
import io.modelcontextprotocol.kotlin.sdk.types.RequestResult
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.long

private const val RESULT: String = "com.davils.kapi/result"

internal object SdkMessages {
    private val UNREADABLE: ProtocolFailure = ProtocolFailure(Int.MIN_VALUE, "The answer cannot be read")

    private val EMPTY: JsonObject = JsonObject(emptyMap())

    private val expired: Set<String> = setOf("timeout")

    @OptIn(ExperimentalMcpApi::class)
    private val typed: Map<String, DeserializationStrategy<RequestResult>> = mapOf(
        MethodNames.INITIALIZE to InitializeResult.serializer(),
        MethodNames.DISCOVER to DiscoverResult.serializer(),
    )

    fun of(message: Message, method: String?): JSONRPCMessage = when (message) {
        is Message.Request -> JSONRPCRequest(idOf(message.id), message.method, message.params)
        is Message.Notification -> JSONRPCNotification(message.method, message.params)
        is Message.Answer -> answerOf(message, method)
    }

    fun of(message: JSONRPCMessage): Message = when (message) {
        is JSONRPCRequest -> {
            Message.Request(idOf(message.id), message.method, objectOf(message.params))
        }

        is JSONRPCNotification -> {
            Message.Notification(message.method, objectOf(message.params))
        }

        is JSONRPCResponse -> {
            Message.Answer(idOf(message.id), Outcome.Success(resultOf(message.result)))
        }

        is JSONRPCError -> {
            Message.Answer(
                idOf(message.id),
                Outcome.Failure(ProtocolFailure(message.error.code, message.error.message, message.error.data)),
            )
        }

        JSONRPCEmptyMessage -> {
            error("The SDK sent an empty message")
        }
    }

    fun isUnreadable(code: Int): Boolean = code == UNREADABLE.code

    fun isExpired(failure: McpException): Boolean {
        val data = failure.data as? JsonObject
        return failure.code == RPCError.ErrorCode.REQUEST_TIMEOUT && data?.keys == expired
    }

    fun resultOf(result: RequestResult): JsonObject {
        if (result is GetTaskPayloadResult) return (result.json[RESULT] ?: result.json).jsonObject
        return McpJson.encodeToJsonElement(RequestResult.serializer(), result) as JsonObject
    }

    private fun idOf(id: RequestId?): JsonPrimitive = when (id) {
        null -> JsonNull
        is RequestId.NumberId -> JsonPrimitive(id.value)
        is RequestId.StringId -> JsonPrimitive(id.value)
    }

    private fun idOf(id: JsonPrimitive): RequestId =
        RequestId.StringId(id.content).takeIf { id.isString } ?: RequestId.NumberId(id.long)

    private fun answerOf(answer: Message.Answer, method: String?): JSONRPCMessage =
        when (val outcome = answer.outcome) {
            is Outcome.Success -> {
                responseOf(answer.id, outcome.value, method)
            }

            is Outcome.Failure -> {
                errorOf(answer.id, outcome.failure)
            }
        }

    private fun responseOf(id: JsonPrimitive, result: JsonObject, method: String?): JSONRPCMessage {
        val response = isolated { JSONRPCResponse(idOf(id), read(result, method)) }
        return response.getOrElse { errorOf(id, UNREADABLE) }
    }

    private fun read(result: JsonObject, method: String?): RequestResult {
        val deserializer = typed[method] ?: return GetTaskPayloadResult(JsonObject(mapOf(RESULT to result)))
        return McpJson.decodeFromJsonElement(deserializer, result)
    }

    private fun errorOf(id: JsonPrimitive, failure: ProtocolFailure): JSONRPCError = JSONRPCError(
        id = id.takeUnless { value -> value is JsonNull }?.let(::idOf),
        error = RPCError(failure.code, failure.message, failure.data),
    )

    private fun objectOf(params: JsonElement?): JsonObject = params as? JsonObject ?: EMPTY
}
