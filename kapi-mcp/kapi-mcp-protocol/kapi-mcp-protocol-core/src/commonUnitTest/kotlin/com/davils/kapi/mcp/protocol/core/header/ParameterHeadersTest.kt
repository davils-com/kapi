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

package com.davils.kapi.mcp.protocol.core.header

import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.fixture.value
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val QUOTED: String = "\"x\""

private fun schemaOf(properties: String): String = """{"type":"object","properties":{$properties}}"""

private fun headersOf(schema: String): List<ParameterHeader> = ParameterHeaders.of(objectOf(schema)).value()

private fun problemOf(schema: String): String =
    ParameterHeaders.of(objectOf(schema)).shouldBeInstanceOf<Outcome.Failure<String>>().failure

private fun ParameterHeader.accepts(value: String?, argument: String): Boolean =
    matches(value, objectOf("""{"a":$argument}"""))

class ParameterHeadersTest : FunSpec({
    context("a schema") {
        test("names the headers of its fields, nested ones too") {
            val nested = """"b":${schemaOf(""""c":{"type":"boolean","x-mcp-header":"Deep"}""")}"""
            val headers = headersOf(schemaOf(""""a":{"type":"string","x-mcp-header":"Region"},$nested,"d":true"""))
            headers.map { header -> header.name to header.path } shouldBe listOf(
                "Mcp-Param-Region" to listOf("a"),
                "Mcp-Param-Deep" to listOf("b", "c"),
            )
            headers.last().valueIn(objectOf("""{"b":{"c":true}}""")) shouldBe "true"
            headers.last().valueIn(objectOf("""{"b":1}""")) shouldBe null
            headers.first().toString() shouldBe "ParameterHeader(Mcp-Param-Region)"
        }

        test("without one names none") {
            headersOf("{}") shouldBe emptyList()
            headersOf("""{"properties":[]}""") shouldBe emptyList()
            headersOf("""{"properties":{"x-mcp-header":{"type":"string"}},"enum":[1,{}]}""") shouldBe emptyList()
        }

        test("is refused when a header is none") {
            val broken = listOf(
                """{"type":"string","x-mcp-header":"a b"}""",
                """{"type":"string","x-mcp-header":""}""",
                """{"type":"string","x-mcp-header":1}""",
                """{"type":"number","x-mcp-header":"A"}""",
                """{"x-mcp-header":"A"}""",
            )
            broken.forEach { property -> problemOf(schemaOf(""""a":$property""")) shouldContain "token" }
        }

        test("is refused when two fields share a header") {
            val twice = """"a":{"type":"string","x-mcp-header":"A"},"b":{"type":"string","x-mcp-header":"a"}"""
            problemOf(schemaOf(twice)) shouldContain "differ"
        }

        test("is refused when a header stands where no argument is") {
            val hidden = """{"oneOf":[{"properties":{"a":{"type":"string","x-mcp-header":"A"}}}]}"""
            problemOf(hidden) shouldContain "property of an object"
        }
    }

    context("a header") {
        val header = headersOf(schemaOf(""""a":{"type":"integer","x-mcp-header":"A"}""")).single()

        test("says what the argument says") {
            header.accepts(value = "x", argument = QUOTED) shouldBe true
            header.accepts(value = "=?base64?eA==?=", argument = QUOTED) shouldBe true
            header.accepts("true", "true") shouldBe true
            header.accepts(null, "null") shouldBe true
            header.matches(null, objectOf("{}")) shouldBe true
        }

        test("says nothing else") {
            header.accepts(value = "X", argument = QUOTED) shouldBe false
            header.accepts(null, "\"x\"") shouldBe false
            header.accepts("null", "null") shouldBe false
            header.accepts(value = "=?base64?!?=", argument = QUOTED) shouldBe false
            header.accepts(value = "=?base64?!?=", argument = "null") shouldBe false
            header.accepts(value = "true", argument = "false") shouldBe false
        }

        test("may write a number in another way, but no other number") {
            header.accepts(value = "1", argument = "1.0") shouldBe true
            header.accepts(value = "1e2", argument = "100") shouldBe true
            header.accepts(value = "1", argument = "\"1.0\"") shouldBe false
            header.accepts(value = "2", argument = "1") shouldBe false
            header.accepts(value = "x", argument = "1") shouldBe false
            header.accepts(value = "9007199254740993", argument = "9007199254740992") shouldBe false
        }
    }
})
