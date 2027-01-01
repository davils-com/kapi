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

package com.davils.kapi.mcp.testing.internal

import com.davils.kapi.mcp.testing.server.FakeAnswer
import com.davils.kapi.mcp.testing.server.FakeRequest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val METHOD: String = "method"

private const val PARAMS: String = "params"

private const val ID: String = "id"

internal object Wire {
    private val version: Pair<String, JsonElement> = "jsonrpc" to JsonPrimitive("2.0")

    fun read(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    fun requestOrNull(message: JsonObject): FakeRequest? {
        val method = message[METHOD] as? JsonPrimitive ?: return null
        val params = message[PARAMS] as? JsonObject ?: JsonObject(emptyMap())
        return FakeRequest(method.content, params, message[ID] as? JsonPrimitive)
    }

    fun notification(method: String, params: JsonObject): String =
        textOf(METHOD to JsonPrimitive(method), PARAMS to params)

    fun request(id: JsonPrimitive, method: String, params: JsonObject): String =
        textOf(ID to id, METHOD to JsonPrimitive(method), PARAMS to params)

    fun answerOrNull(id: JsonPrimitive, answer: FakeAnswer): String? = when (answer) {
        is FakeAnswer.Result -> textOf(ID to id, "result" to answer.result)
        is FakeAnswer.Refusal -> textOf(ID to id, "error" to errorOf(answer))
        FakeAnswer.Silence -> null
    }

    private fun errorOf(refusal: FakeAnswer.Refusal): JsonObject {
        val error = mapOf("code" to JsonPrimitive(refusal.code), "message" to JsonPrimitive(refusal.message))
        val data = refusal.data?.let { found -> mapOf("data" to found) }
        return JsonObject(error + data.orEmpty())
    }

    private fun textOf(vararg members: Pair<String, JsonElement>): String {
        val message = JsonObject(mapOf(version) + members)
        return message.toString()
    }
}
