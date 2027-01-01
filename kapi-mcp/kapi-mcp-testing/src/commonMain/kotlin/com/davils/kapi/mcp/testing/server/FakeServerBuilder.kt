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

package com.davils.kapi.mcp.testing.server

import com.davils.kore.core.annotation.DavilsDsl
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val COMPLETE: String = "complete"

/**
 * Declares a [FakeServer]. Not thread-safe; the server it builds is.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class FakeServerBuilder internal constructor() {
    internal val answers: MutableMap<String, suspend (FakeRequest) -> FakeAnswer> = mutableMapOf()

    /**
     * How the server calls itself; `fake` by default.
     *
     * @since 2.3.0
     */
    public var name: String = "fake"

    /**
     * Which version the server claims to be; `1` by default.
     *
     * @since 2.3.0
     */
    public var version: String = "1"

    /**
     * The version of the protocol the server speaks; `2026-07-28` by default. With an older one it begins with a
     * handshake and does not know `server/discover`.
     *
     * @since 2.3.0
     */
    public var protocolVersion: String = FakeServer.STATELESS

    /**
     * What the server offers; tools, resources and prompts by default.
     *
     * @since 2.3.0
     */
    public var capabilities: JsonObject =
        JsonObject(listOf("tools", "resources", "prompts").associateWith { JsonObject(emptyMap()) })

    /**
     * What the server tells the model about itself, or `null`.
     *
     * @since 2.3.0
     */
    public var instructions: String? = null

    /**
     * Sets what the server says to a method. The last one set for a method counts, also for `server/discover` and
     * `initialize`, which the server answers by itself otherwise. A method without an answer is refused as unknown.
     *
     * @param method the method, such as `tools/call`.
     * @param answer answers a request. It may speak first, such as with [FakeServer.tell].
     * @since 2.3.0
     */
    public fun on(method: String, answer: suspend (request: FakeRequest) -> FakeAnswer) {
        answers[method] = answer
    }

    /**
     * Sets the tools the server lists, as one page.
     *
     * @param definitions the tools as the protocol writes them, each one JSON object, such as
     * `{"name":"echo","inputSchema":{"type":"object"}}`.
     * @throws IllegalArgumentException if one of them is no JSON object.
     * @since 2.3.0
     */
    public fun tools(vararg definitions: String) {
        val listed = JsonArray(definitions.map { definition -> Json.parseToJsonElement(definition).jsonObject })
        val result = mapOf("resultType" to JsonPrimitive(COMPLETE), "tools" to listed)
        on("tools/list") { FakeAnswer.Result(JsonObject(result)) }
    }

    /**
     * Sets what every tool of the server answers.
     *
     * @param text the text of the result.
     * @since 2.3.0
     */
    public fun answers(text: String) {
        val content = JsonObject(mapOf("type" to JsonPrimitive("text"), "text" to JsonPrimitive(text)))
        val result = mapOf("resultType" to JsonPrimitive(COMPLETE), "content" to JsonArray(listOf(content)))
        on("tools/call") { FakeAnswer.Result(JsonObject(result)) }
    }
}
