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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.SubscriptionFilter
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val URI: String = "note://a"

private fun objectOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

private fun wanting(members: String): JsonObject = objectOf("""{"notifications":$members}""")

private fun filterOf(lists: Set<String> = emptySet(), resources: List<String> = emptyList()): SubscriptionFilter =
    SubscriptionFilter(lists = lists, resources = resources)

class SubscriptionJsonTest : FunSpec({
    test("a client says which lists and which resources it wants to be told about") {
        val everything = """{"toolsListChanged":true,"promptsListChanged":true,"resourcesListChanged":true}"""
        val lists = setOf(MethodNames.TOOLS_CHANGED, MethodNames.PROMPTS_CHANGED, MethodNames.RESOURCES_CHANGED)
        SubscriptionJson.read(wanting(everything)) shouldBe Outcome.Success(filterOf(lists = lists))

        val some = """{"toolsListChanged":false,"resourceSubscriptions":["$URI","$URI"],"other":1}"""
        SubscriptionJson.read(wanting(some)) shouldBe Outcome.Success(filterOf(resources = listOf(URI)))
        SubscriptionJson.read(wanting("{}")) shouldBe Outcome.Success(filterOf())
    }

    test("what is no filter is refused") {
        val broken = listOf(
            objectOf("{}"),
            wanting("1"),
            wanting("""{"toolsListChanged":1}"""),
            wanting("""{"toolsListChanged":"true"}"""),
            wanting("""{"toolsListChanged":{}}"""),
            wanting("""{"resourceSubscriptions":"$URI"}"""),
            wanting("""{"resourceSubscriptions":[1]}"""),
        )
        broken.forEach { params ->
            val refused = SubscriptionJson.read(params).shouldBeInstanceOf<Outcome.Failure<ProtocolFailure>>()
            refused.failure.code shouldBe ErrorCodes.INVALID_PARAMS
        }
    }

    test("a filter is written as it is read") {
        val filter = filterOf(lists = setOf(MethodNames.PROMPTS_CHANGED), resources = listOf(URI))
        val written = SubscriptionJson.write(filter)
        written shouldBe wanting("""{"promptsListChanged":true,"resourceSubscriptions":["$URI"]}""")
        SubscriptionJson.read(written) shouldBe Outcome.Success(filter)
        SubscriptionJson.write(filterOf()) shouldBe wanting("{}")
    }

    test("a filter names tasks") {
        val filter = SubscriptionFilter(lists = emptySet(), resources = emptyList(), tasks = listOf("a", "b", "a"))
        val written = SubscriptionJson.write(filter)
        written shouldBe wanting("""{"taskIds":["a","b"]}""")
        SubscriptionJson.read(written) shouldBe Outcome.Success(filter)
        filter shouldNotBe filterOf()
    }

    test("a message says which subscription it belongs to and keeps the rest") {
        val stamped = SubscriptionJson.stamped(objectOf("""{"uri":"$URI","_meta":{"a":1}}"""), JsonPrimitive(2))
        stamped shouldBe objectOf("""{"uri":"$URI","_meta":{"a":1,"io.modelcontextprotocol/subscriptionId":2}}""")
        val named = SubscriptionJson.stamped(objectOf("{}"), JsonPrimitive("2"))
        named shouldBe objectOf("""{"_meta":{"io.modelcontextprotocol/subscriptionId":"2"}}""")
    }

    test("the subscription of a message is read from what the message says about itself") {
        listOf(JsonPrimitive(2), JsonPrimitive("2")).forEach { id ->
            SubscriptionJson.idIn(SubscriptionJson.stamped(objectOf("{}"), id)) shouldBe id
        }
        val strange = listOf(
            "{}",
            """{"_meta":1}""",
            """{"_meta":{}}""",
            """{"_meta":{"io.modelcontextprotocol/subscriptionId":{}}}""",
        )
        strange.forEach { text -> SubscriptionJson.idIn(objectOf(text)) shouldBe null }
    }

    test("a filter is a value and shows no resource") {
        val filter = filterOf(lists = setOf("a"), resources = listOf(URI))
        filter shouldBe filterOf(lists = setOf("a"), resources = listOf(URI))
        filter.hashCode() shouldBe filterOf(lists = setOf("a"), resources = listOf(URI)).hashCode()
        filter shouldNotBe filterOf(lists = setOf("b"), resources = listOf(URI))
        filter shouldNotBe filterOf(lists = setOf("a"))
        filter.equals("a") shouldBe false
        filter.toString() shouldBe "SubscriptionFilter(lists=[a], resources=1, tasks=0)"
    }
})
