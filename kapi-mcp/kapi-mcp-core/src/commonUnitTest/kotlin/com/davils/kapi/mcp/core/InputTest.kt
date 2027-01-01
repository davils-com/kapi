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

package com.davils.kapi.mcp.core

import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.Root
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private fun schemaOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

private fun formOf(schema: String): InputRequest.Form =
    InputRequest.Form(key = "a", message = "b", schema = schemaOf(schema))

class InputTest : FunSpec({
    test("every question has a kind") {
        val sampling = InputRequest.Sampling(key = "a", messages = listOf(PromptMessage.user("b")), maxTokens = 1)
        val kinds = listOf(
            formOf("{}"),
            InputRequest.Link(key = "a", message = "b", url = "https://example.com"),
            sampling,
            InputRequest.Roots("a"),
        ).map(InputRequest::kind)
        kinds shouldBe InputKind.entries
    }

    test("a form knows what its fields hold at first") {
        val properties = """{"a":{"type":"string","default":"x"},"b":{"default":null},"c":{"type":"string"},"d":1}"""
        formOf("""{"type":"object","properties":$properties}""").defaults shouldBe schemaOf("""{"a":"x","b":null}""")
        listOf("{}", """{"properties":[]}""").forEach { schema -> formOf(schema).defaults shouldBe schemaOf("{}") }
    }

    test("a model may write at least one token") {
        shouldThrow<IllegalArgumentException> {
            InputRequest.Sampling(key = "a", messages = emptyList(), maxTokens = 0)
        }
    }

    test("a root is a folder") {
        shouldThrow<IllegalArgumentException> { Root("https://example.com") }
        val folders = InputAnswer.Roots(listOf(Root("file:///a"))).folders
        folders.single().name shouldBe null
    }
})
