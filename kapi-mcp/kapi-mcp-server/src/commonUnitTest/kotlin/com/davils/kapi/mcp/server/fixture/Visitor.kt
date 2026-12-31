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

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.preparePost
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.HttpStatement
import kotlinx.serialization.json.JsonObject

internal class Visitor(private val client: HttpClient) {
    suspend fun ask(message: JsonObject, block: HttpRequestBuilder.() -> Unit = {}): HttpResponse = post {
        sending(message.toString())
        describing(message)
        block()
    }

    suspend fun answered(message: JsonObject): JsonObject = answerOf(ask(message))

    suspend fun result(message: JsonObject): JsonObject = answered(message).member("result")

    suspend fun called(method: String, params: String): JsonObject = result(stateless(method, params))

    suspend fun codeFor(method: String, params: String, own: JsonObject = JsonObject(emptyMap())): Int =
        answered(stateless(method = method, params = params, own = own)).code()

    suspend fun tell(
        message: JsonObject,
        session: String? = null,
        block: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse = post {
        sending(message.toString())
        session?.let { id -> header(key = SESSION, value = id) }
        block()
    }

    suspend fun post(block: HttpRequestBuilder.() -> Unit): HttpResponse = client.post(MCP, block)

    suspend fun get(path: String = MCP, block: HttpRequestBuilder.() -> Unit = {}): HttpResponse =
        client.get(path, block)

    suspend fun delete(block: HttpRequestBuilder.() -> Unit): HttpResponse = client.delete(MCP, block)

    suspend fun preparedPost(block: HttpRequestBuilder.() -> Unit): HttpStatement = client.preparePost(MCP, block)

    suspend fun preparedGet(block: HttpRequestBuilder.() -> Unit): HttpStatement = client.prepareGet(MCP, block)
}
