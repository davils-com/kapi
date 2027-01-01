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

import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val SCHEMA: String = """{"type":"object","properties":{}}"""

private const val FORM: String = """{"method":"elicitation/create",""" +
    """"params":{"mode":"form","message":"Sure?","requestedSchema":$SCHEMA}}"""

private const val LINK: String = """{"method":"elicitation/create",""" +
    """"params":{"mode":"url","message":"Sign in","url":"https://example.com/sign-in"}}"""

private fun objectOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

private fun formsOf(vararg keys: String): Map<String, InputKind> = keys.associateWith { InputKind.Form }

private fun codeOf(outcome: Outcome<*, ProtocolFailure>): Int =
    outcome.shouldBeInstanceOf<Outcome.Failure<ProtocolFailure>>().failure.code

class InputRoundJsonTest : FunSpec({
    test("a result that asks holds every question and the state") {
        val form = InputRequest.Form(key = "a", message = "Sure?", schema = objectOf(SCHEMA))
        val link = InputRequest.Link(key = "b", message = "Sign in", url = "https://example.com/sign-in")

        InputRoundJson.write(listOf(form, link), "secret") shouldBe objectOf(
            """{"resultType":"input_required","inputRequests":{"a":$FORM,"b":$LINK},"requestState":"secret"}""",
        )
    }

    test("the state is a string or absent") {
        InputRoundJson.stateIn(objectOf("{}")) shouldBe Outcome.Success(null)
        InputRoundJson.stateIn(objectOf("""{"requestState":"a"}""")) shouldBe Outcome.Success("a")
        codeOf(InputRoundJson.stateIn(objectOf("""{"requestState":1}"""))) shouldBe ErrorCodes.INVALID_PARAMS
        codeOf(InputRoundJson.stateIn(objectOf("""{"inputResponses":[]}"""))) shouldBe ErrorCodes.INVALID_PARAMS
    }

    test("only answers to what was asked are read") {
        val params = objectOf(
            """{"inputResponses":{"a":{"action":"accept","content":{"n":1}},"b":{"action":"decline"},"x":1}}""",
        )
        val accepted = InputAnswer.Accepted(objectOf("""{"n":1}"""))

        InputRoundJson.answersIn(params, formsOf("a")) shouldBe Outcome.Success(mapOf("a" to accepted))
        InputRoundJson.answersIn(params, formsOf("a", "b", "c")) shouldBe
            Outcome.Success(mapOf("a" to accepted, "b" to InputAnswer.Declined))
        codeOf(InputRoundJson.answersIn(params, formsOf("x"))) shouldBe ErrorCodes.INVALID_PARAMS
        InputRoundJson.answersIn(objectOf("{}"), formsOf("a")) shouldBe Outcome.Success(emptyMap())
    }

    test("a request and its repetitions are about the same") {
        val repeated = objectOf("""{"name":"a","_meta":{},"requestState":"s","inputResponses":{}}""")

        InputRoundJson.subjectOf(repeated) shouldBe objectOf("""{"name":"a"}""")
    }

    test("the order of members makes no difference") {
        val first = CanonicalJson.write(objectOf("""{"b":[{"d":1,"c":"x"}],"a":null}"""))

        first shouldBe """{"a":null,"b":[{"c":"x","d":1}]}"""
        CanonicalJson.write(objectOf("""{"a":null,"b":[{"c":"x","d":1}]}""")) shouldBe first
    }
})
