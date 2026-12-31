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
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.fixture.value
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.failureOrNull
import com.davils.kore.core.outcome.getOrNull
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonObject

private const val PAGE: String = "https://example.com/a?b=c"

private const val METHOD: String = "elicitation/create"

private fun linkTo(url: String): JsonObject = objectOf("""{"mode":"url","message":"Visit","url":"$url"}""")

class InputReadingTest : FunSpec({
    test("a question reads as it was written") {
        val schema = objectOf("""{"type":"object","properties":{}}""")
        val table = listOf(
            InputRequest.Form(key = "a", message = "Who?", schema = schema),
            InputRequest.Link(key = "a", message = "Visit", url = PAGE),
        )
        table.forEach { request ->
            InputJson.read("a", InputJson.write(request)) shouldBe Outcome.Success(request)
        }
        val older = JsonObject(InputJson.write(table.first()) - "mode")
        InputJson.read("a", older) shouldBe Outcome.Success(table.first())
    }

    test("a question that cannot be shown is none") {
        val table = mapOf(
            "{}" to "message must be a string",
            """{"message":"a","mode":"voice"}""" to "mode must be form or url",
            """{"message":"a"}""" to "requestedSchema must be an object",
            """{"message":"a","mode":"url"}""" to "url must be a string",
        )
        table.forEach { [text, problem] -> InputJson.read("a", objectOf(text)) shouldBe Outcome.Failure(problem) }
    }

    test("only an address of the web is one to visit") {
        val table = listOf("javascript:alert(1)", "file:///etc/passwd", "https://", "https://a b", "HTTP://a\\u0007")
        table.forEach { url ->
            val read = InputJson.read("a", linkTo(url))
            read shouldBe Outcome.Failure("url must be an address of http or https")
        }
        InputJson.read("a", linkTo("HTTP://localhost:1/a")).getOrNull()?.key shouldBe "a"
    }

    test("what the user said is written") {
        val table = listOf(
            InputJson.answer(InputAnswer.Accepted(objectOf("""{"c":1}""")), isLink = false) to
                """{"action":"accept","content":{"c":1}}""",
            InputJson.answer(InputAnswer.Accepted(), isLink = false) to """{"action":"accept","content":{}}""",
            InputJson.answer(InputAnswer.Accepted(), isLink = true) to """{"action":"accept"}""",
            InputJson.answer(InputAnswer.Declined, isLink = false) to """{"action":"decline"}""",
            InputJson.answer(InputAnswer.Cancelled, isLink = true) to """{"action":"cancel"}""",
        )
        table.forEach { [written, expected] -> written shouldBe objectOf(expected) }
    }

    test("a round reads what the server asks and wants back") {
        val asked = """{"a":{"method":"$METHOD","params":{"b":1}},"c":{"method":"d"}}"""
        val round = InputRoundJson.read(objectOf("""{"inputRequests":$asked,"requestState":"e"}""")).value()
        val questions = round.questions
        questions.mapValues { [_, question] -> question.method to question.params } shouldBe
            mapOf("a" to (METHOD to objectOf("""{"b":1}""")), "c" to ("d" to objectOf("{}")))
        round.state shouldBe "e"
        round.toString() shouldBe "InputRound(2 questions)"
        questions.getValue("a").toString() shouldBe "InputQuestion(\"$METHOD\")"
    }

    test("a round that asks nothing or too much is none") {
        val many = (0..16).joinToString { number -> """"$number":{"method":"a"}""" }
        val table = mapOf(
            "{}" to "inputRequests or requestState is missing",
            """{"inputRequests":{}}""" to "inputRequests or requestState is missing",
            """{"inputRequests":[]}""" to "inputRequests must be an object",
            """{"inputRequests":{"a":1}}""" to "inputRequests must be an object",
            """{"inputRequests":{"a":{}}}""" to "method must be a string",
            """{"requestState":1}""" to "requestState must be a string",
            """{"inputRequests":{$many}}""" to "inputRequests has more than 16 entries",
        )
        table.forEach { [text, problem] -> InputRoundJson.read(objectOf(text)).failureOrNull() shouldBe problem }
        InputRoundJson.read(objectOf("""{"requestState":"a"}""")).getOrNull()?.questions shouldBe emptyMap()
    }

    test("a request is repeated with the answers of this round only") {
        val first = InputRoundJson.answering(objectOf("""{"name":"a"}"""), mapOf("b" to objectOf("{}")), "c")
        first shouldBe objectOf("""{"name":"a","inputResponses":{"b":{}},"requestState":"c"}""")
        InputRoundJson.answering(first, emptyMap(), null) shouldBe objectOf("""{"name":"a"}""")
    }
})
