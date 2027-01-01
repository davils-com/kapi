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

import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.Root
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.failureOrNull
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

private const val TOKENS: Int = 100

private const val WARMTH: Double = 0.5

private const val HI: String = """{"role":"user","content":{"type":"text","text":"Hi"}}"""

private val whole: InputRequest.Sampling = InputRequest.Sampling(
    key = "a",
    messages = listOf(PromptMessage.user("Hi"), PromptMessage.assistant("Yes")),
    maxTokens = TOKENS,
    systemPrompt = "Be kind.",
    temperature = WARMTH,
    stopSequences = listOf("x"),
    preferences = objectOf("""{"speedPriority":1}"""),
)

class SamplingJsonTest : FunSpec({
    test("a request for a model reads as it was written") {
        val brief = InputRequest.Sampling(key = "a", messages = listOf(PromptMessage.user("Hi")), maxTokens = 1)
        SamplingJson.write(brief) shouldBe objectOf("""{"messages":[$HI],"maxTokens":1}""")
        listOf(whole, brief).forEach { request ->
            SamplingJson.read("a", SamplingJson.write(request)) shouldBe Outcome.Success(request)
        }
    }

    test("a request for a model has a form") {
        val table = mapOf(
            """{"messages":[$HI]}""" to "maxTokens must be a number above zero",
            """{"messages":[$HI],"maxTokens":0}""" to "maxTokens must be a number above zero",
            """{"messages":[$HI],"maxTokens":1,"tools":[]}""" to "tools are not supported",
        )
        table.forEach { [text, problem] -> SamplingJson.read("a", objectOf(text)).failureOrNull() shouldBe problem }
        listOf("""{"maxTokens":1}""", """{"messages":[1],"maxTokens":1}""").forEach { text ->
            val problem = SamplingJson.read("a", objectOf(text)).failureOrNull()
            problem.shouldNotBeNull()
        }
    }

    test("what a model said reads as it was written") {
        val parts = listOf(Content.Text("a"), Content.Text("b"))
        val table = listOf(
            InputAnswer.Sampled(listOf(Content.Text("a")), model = "m", stopReason = "endTurn"),
            InputAnswer.Sampled(parts, model = "m"),
        )
        table.forEach { said -> SamplingJson.answerOrNull(SamplingJson.answer(said)) shouldBe said }
        SamplingJson.answer(table.first()) shouldBe
            objectOf("""{"role":"assistant","content":{"type":"text","text":"a"},"model":"m","stopReason":"endTurn"}""")
    }

    test("an answer is read as what was asked for") {
        val roots = InputAnswer.Roots(listOf(Root(uri = "file:///a", name = "A"), Root("file:///b")))
        val said = """{"content":{"type":"text","text":"a"},"model":"m"}"""
        val table = listOf(
            Triple(InputKind.Form, """{"action":"decline"}""", InputAnswer.Declined),
            Triple(InputKind.Link, """{"action":"cancel"}""", InputAnswer.Cancelled),
            Triple(InputKind.Sampling, said, InputAnswer.Sampled(listOf(Content.Text("a")), "m")),
            Triple(InputKind.Roots, RootsJson.answer(roots).toString(), roots),
            Triple(InputKind.Sampling, """{"action":"decline"}""", null),
            Triple(InputKind.Sampling, """{"model":"m"}""", null),
            Triple(InputKind.Roots, said, null),
            Triple(InputKind.Roots, """{"roots":[{"uri":"https://example.com"}]}""", null),
            Triple(InputKind.Roots, """{"roots":[1]}""", null),
        )
        table.forEach { [kind, text, answer] -> QuestionJson.answerOrNull(objectOf(text), kind) shouldBe answer }
    }

    test("every kind of question has its method") {
        val questions = listOf(whole, InputRequest.Roots("b")).map(QuestionJson::write)
        questions.map { question -> question.method } shouldBe listOf("sampling/createMessage", "roots/list")
        questions.last().params shouldBe objectOf("{}")
    }
})
