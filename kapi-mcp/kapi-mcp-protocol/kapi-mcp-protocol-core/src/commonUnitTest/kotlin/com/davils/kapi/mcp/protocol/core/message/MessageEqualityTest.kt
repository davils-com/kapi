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

package com.davils.kapi.mcp.protocol.core.message

import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.request.PromptParams
import com.davils.kapi.mcp.protocol.core.request.ToolParams
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val nothing: JsonObject = JsonObject(emptyMap())

private val some: JsonObject = objectOf("""{"a":1}""")

private val one: JsonPrimitive = JsonPrimitive(1)

private val two: JsonPrimitive = JsonPrimitive(2)

private fun values(): List<Any> = listOf(
    Message.Request(one, "a", nothing),
    Message.Request(two, "a", nothing),
    Message.Request(one, "b", nothing),
    Message.Request(one, "a", some),
    Message.Notification("a", nothing),
    Message.Notification("b", nothing),
    Message.Notification("a", some),
    Message.Answer(one, Outcome.Success(nothing)),
    Message.Answer(two, Outcome.Success(nothing)),
    Message.Answer(one, Outcome.Success(some)),
    ProtocolFailure(1, "a"),
    ProtocolFailure(2, "a"),
    ProtocolFailure(1, "b"),
    ProtocolFailure(1, "a", one),
    Party(name = "a", version = "1"),
    Party(name = "b", version = "1"),
    Party(name = "a", version = "2"),
    Party(name = "a", version = "1", title = "A"),
)

class MessageEqualityTest : FunSpec({
    test("values are equal when all they hold is") {
        val [first, second] = values() to values()
        first shouldBe second
        first.map(Any::hashCode) shouldBe second.map(Any::hashCode)
        first.toSet() shouldHaveSize first.size
        first.none { value -> value.equals("a") } shouldBe true
        val request: Message = Message.Request(id = one, method = "a", params = nothing)
        request shouldNotBe Message.Notification(method = "a", params = nothing)
    }

    test("parameters show the name alone") {
        ToolParams("t", some).toString() shouldBe """ToolParams("t")"""
        PromptParams("p", mapOf("a" to "secret")).toString() shouldBe """PromptParams("p")"""
        ProtocolFailure(1, "secret").toString() shouldBe "ProtocolFailure(1)"
    }
})
