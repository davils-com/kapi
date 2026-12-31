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

package com.davils.kapi.mcp.client.fixture

import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.Headers
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal class Asked(
    val verb: String,
    val url: String,
    val body: String,
    private val headers: Headers = Headers.Empty,
) {
    val json: JsonObject = objectOf(body.takeIf { text -> text.startsWith("{") } ?: "{}")

    val method: String get() = textIn(json, "method") ?: verb

    val params: JsonObject get() = json["params"]?.jsonObject ?: JsonObject(emptyMap())

    val id: JsonElement get() = json["id"] ?: JsonNull

    val form: Map<String, String> get() = Forms.fields(body)

    fun header(name: String): String? = headers[name]

    fun result(text: String): Served = Served(body = message("result", text))

    fun refusal(code: Int, message: String = "no", status: Int = 200): Served {
        val error = message(member = "error", text = """{"code":$code,"message":"$message"}""")
        return Served(status = status, body = error)
    }

    fun last(text: String): String = "data: " + message("result", text)

    private fun message(member: String, text: String): String = """{"jsonrpc":"2.0","id":$id,"$member":$text}"""

    companion object {
        suspend fun of(request: HttpRequestData): Asked = Asked(
            verb = request.method.value,
            url = request.url.toString(),
            body = request.body.toByteArray().decodeToString(),
            headers = request.headers,
        )
    }
}
