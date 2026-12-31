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

package com.davils.kapi.mcp.server.fixture

import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

internal const val MCP: String = "/mcp"

internal const val STATELESS: String = "2026-07-28"

internal const val HANDSHAKE: String = "2025-11-25"

internal const val SESSION: String = "Mcp-Session-Id"
internal const val VERSION: String = "MCP-Protocol-Version"
internal const val OK: Int = 200

internal const val ACCEPTED: Int = 202

internal const val NO_CONTENT: Int = 204

internal const val BAD_REQUEST: Int = 400

internal const val UNAUTHORIZED: Int = 401

internal const val FORBIDDEN: Int = 403

internal const val NOT_FOUND: Int = 404

internal const val METHOD_NOT_ALLOWED: Int = 405

internal const val UNAVAILABLE: Int = 503

internal const val INVALID_PARAMS: Int = -32_602

internal const val INVALID_REQUEST: Int = -32_600

internal const val HEADER_MISMATCH: Int = -32_020

private const val META: String =
    """{"io.modelcontextprotocol/protocolVersion":"$STATELESS",""" +
        """"io.modelcontextprotocol/clientCapabilities":{},""" +
        """"io.modelcontextprotocol/clientInfo":{"name":"probe","version":"1"}}"""

private const val PARAMS: String = "params"

private const val EVENT: String = "data: "

internal val meta: JsonObject = objectOf(META)

internal val handshake: JsonObject = message(
    method = "initialize",
    params = """{"protocolVersion":"$HANDSHAKE","capabilities":{},"clientInfo":{"name":"probe","version":"1"}}""",
)

internal fun message(method: String, params: String = "{}", id: String? = "1"): JsonObject {
    val members = mapOf("jsonrpc" to JsonPrimitive("2.0"), "method" to JsonPrimitive(method))
    val own = id?.let { text -> mapOf("id" to Json.parseToJsonElement(text)) }.orEmpty()
    return JsonObject(members + own + (PARAMS to objectOf(params)))
}

internal fun stateless(method: String, params: String = "{}", own: JsonObject = JsonObject(emptyMap())): JsonObject {
    val message = message(method, params)
    val given = message.getValue(PARAMS).jsonObject
    return JsonObject(message + (PARAMS to JsonObject(given + ("_meta" to JsonObject(meta + own)))))
}

internal val CALLING: JsonObject = stateless(method = "tools/call", params = """{"name":"$WAIT"}""")

internal fun HttpRequestBuilder.accepting(host: String = "localhost") {
    header(key = "Host", value = host)
    header(key = "Accept", value = "application/json, text/event-stream")
}

internal fun HttpRequestBuilder.sending(text: String) {
    accepting()
    header(key = "Content-Type", value = "application/json")
    setBody(text)
}

internal fun HttpRequestBuilder.describing(message: JsonObject) {
    val params = message[PARAMS]?.jsonObject.orEmpty()
    val subject = params["name"] ?: params["uri"] ?: params["taskId"]
    header(key = VERSION, value = STATELESS)
    header(key = "Mcp-Method", value = message.text("method"))
    (subject as? JsonPrimitive)?.contentOrNull?.let { name -> header(key = "Mcp-Name", value = name) }
    val argument = (params["arguments"] as? JsonObject)?.get("text") as? JsonPrimitive
    argument?.let { value -> header(key = "Mcp-Param-Text", value = value.content) }
}

internal suspend fun messagesOf(response: HttpResponse): List<JsonObject> {
    val text = response.bodyAsText()
    if (text.startsWith('{')) return listOf(objectOf(text))
    val events = text.lines().filter { line -> line.startsWith(EVENT) && line.length > EVENT.length }
    return events.map { line -> objectOf(line.removePrefix(EVENT)) }
}

internal suspend fun answerOf(response: HttpResponse): JsonObject = messagesOf(response).last()

internal suspend fun resultOf(response: HttpResponse): JsonObject = answerOf(response).member("result")

internal fun JsonObject.member(name: String): JsonObject = getValue(name).jsonObject

internal fun JsonObject.text(name: String): String = (get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()

internal fun JsonObject.within(vararg names: String): JsonObject =
    names.fold(this) { value, name -> value.member(name) }

internal fun JsonObject.code(): Int {
    val code = member("error").text("code")
    return code.toInt()
}

internal fun JsonElement?.isAbsent(): Boolean = this == null || this is JsonNull
