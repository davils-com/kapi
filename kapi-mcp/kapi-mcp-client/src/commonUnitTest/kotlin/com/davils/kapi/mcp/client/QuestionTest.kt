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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.client.fixture.ASKING_FORM
import com.davils.kapi.mcp.client.fixture.ASKING_LINK
import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.DONE
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.ELICIT
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.READ
import com.davils.kapi.mcp.client.fixture.STATE
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.abilities
import com.davils.kapi.mcp.client.fixture.accepting
import com.davils.kapi.mcp.client.fixture.answers
import com.davils.kapi.mcp.client.fixture.asking
import com.davils.kapi.mcp.client.fixture.declining
import com.davils.kapi.mcp.client.fixture.eventsOf
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.fixture.textIn
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.question.QuestionHandler
import com.davils.kapi.mcp.client.question.Root
import com.davils.kapi.mcp.client.question.RootSource
import com.davils.kapi.mcp.client.question.SamplingHandler
import com.davils.kapi.mcp.client.question.SamplingRequest
import com.davils.kapi.mcp.client.question.SamplingResult
import com.davils.kapi.mcp.client.question.ServerQuestion
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.ToolResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private const val TOO_OFTEN: String = "The server asks too often"

private const val SAMPLE: String = "sampling/createMessage"

private const val NOTE: String = "note://a"

private const val ROUNDS: Int = 2

private const val TOKENS: Int = 10

private const val WARMTH: Double = 0.5

private fun siteOf(vararg questions: String, state: String? = "s"): Site = Site.modern {
    on(CALL) { asked ->
        val round = count(CALL) - 1
        asked.result(questions.getOrNull(round)?.let { question -> asking(question, state) } ?: DONE)
    }
}

private fun sampling(params: String): String = """"s":{"method":"$SAMPLE","params":$params}"""

private fun told(configure: ConnectionSettingsBuilder.() -> Unit): ConnectionSettingsBuilder.() -> Unit = configure

class QuestionTest : FunSpec({
    test("a question is answered by the application, and the call is made again with the answer") {
        val seen = mutableListOf<ServerQuestion>()
        val handler = QuestionHandler { question ->
            seen += question
            accepting.answer(question)
        }
        val site = siteOf(ASKING_FORM, ASKING_LINK)
        val caller = Caller(clientName = "me")
        val events = eventsOf(count = 3) { bus ->
            site.connected({
                events = bus
                answers {
                    forms = handler
                    links = handler
                }
            }) { connection ->
                val context = callContext { this.caller = caller }
                connection.call(ECHO, context = context).value() shouldBe ToolResult.text("done")
            }
        }
        val calls = site.asked.filter { asked -> asked.method == CALL }
        calls.map { asked -> asked.answers() } shouldBe listOf(
            null,
            objectOf("""{"a":{"action":"accept","content":{"name":"Ada"}}}"""),
            objectOf("""{"b":{"action":"accept"}}"""),
        )
        calls.map { asked -> textIn(asked.params, STATE) } shouldBe listOf(null, "s", "s")
        calls.map { asked -> textIn(asked.params, "name") }.toSet() shouldBe setOf(ECHO)
        seen.map(ServerQuestion::toString) shouldBe
            listOf("""ServerQuestion("notes", Form("a"))""", """ServerQuestion("notes", Link("b"))""")
        seen.map { question -> question.subject to question.caller }.toSet() shouldBe setOf(ECHO to caller)
        events.drop(1) shouldBe
            listOf("Asked(notes, Form, isAnswered=true)", "Asked(notes, Link, isAnswered=true)")
    }

    test("a server learns what the application answers, and nothing else") {
        val table = mapOf(
            told { } to """{"extensions":{"io.modelcontextprotocol/tasks":{}}}""",
            told { tasks { isEnabled = false } } to "{}",
            told {
                tasks { isEnabled = false }
                answers { links = declining }
            } to """{"elicitation":{"url":{}}}""",
            told {
                tasks { isEnabled = false }
                answers {
                    isPassingOn = true
                    roots = RootSource { emptyList() }
                    sampling = SamplingHandler { null }
                }
            } to """{"elicitation":{"form":{},"url":{}},"sampling":{},"roots":{}}""",
        )
        table.forEach { [configure, abilities] ->
            val site = Site.modern()
            site.connected(configure) { connection -> connection.call(ECHO).value() }
            site.last(CALL).abilities() shouldBe objectOf(abilities)
        }
    }

    test("what nobody answers ends the call") {
        val declined = told { answers { forms = declining } }
        val table = listOf(
            ASKING_FORM to told { },
            ASKING_FORM to told { answers { links = declining } },
            ASKING_LINK to declined,
            """"a":{"method":"tools/call"}""" to declined,
            """"a":{"method":"$ELICIT"}""" to declined,
            sampling("{}") to told { answers { sampling = SamplingHandler { null } } },
        )
        table.forEach { [question, configure] ->
            siteOf(question).connected(configure) { connection ->
                connection.call(ECHO).failure() shouldBe RemoteFailure.Unsupported
            }
        }
    }

    test("a person who does not answer, or whose dialog breaks, has cancelled") {
        val table = listOf(
            QuestionHandler { InputAnswer.Cancelled },
            QuestionHandler { error("broken") },
            QuestionHandler { awaitCancellation() },
        )
        table.forEach { handler ->
            val site = siteOf(ASKING_FORM)
            site.connected({
                answers {
                    forms = handler
                    timeout = 20.milliseconds
                }
            }) { connection -> connection.call(ECHO).value() }
            site.last(CALL).answers() shouldBe objectOf("""{"a":{"action":"cancel"}}""")
        }
    }

    test("a server that wants nothing but its state back gets it, but not for ever") {
        val site = siteOf("", "")
        site.connected { connection -> connection.call(ECHO).value() }
        val last = site.last(CALL)
        listOf(textIn(last.params, STATE), last.answers()) shouldBe listOf("s", null)

        val endless = Site.modern { on(CALL) { asked -> asked.result(asking(questions = "", state = "s")) } }
        endless.connected({ answers { maxRounds = ROUNDS } }) { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.Malformed(TOO_OFTEN)
        }
        endless.count(CALL) shouldBe ROUNDS + 1
    }

    test("the model of the application answers a server that may ask it") {
        val seen = mutableListOf<SamplingRequest>()
        val params = """{"maxTokens":$TOKENS,"systemPrompt":"Be kind.","temperature":$WARMTH,"stopSequences":["x"],""" +
            """"modelPreferences":{"speedPriority":1},"messages":[""" +
            """{"role":"user","content":[{"type":"text","text":"Hi"},{"type":"text","text":"you"}]},""" +
            """{"role":"assistant","content":{"type":"text","text":"Yes"}}]}"""
        val site = siteOf(sampling(params))
        site.connected({
            answers {
                sampling = SamplingHandler { request ->
                    seen += request
                    SamplingResult(content = Content.Text("Hello"), model = "m", stopReason = "endTurn")
                }
            }
        }) { connection -> connection.call(ECHO).value() }
        val content = """{"type":"text","text":"Hello"}"""
        site.last(CALL).answers() shouldBe
            objectOf("""{"s":{"role":"assistant","content":$content,"model":"m","stopReason":"endTurn"}}""")
        val request = seen.single()
        request.messages shouldBe
            listOf(PromptMessage.user("Hi"), PromptMessage.user("you"), PromptMessage.assistant("Yes"))
        listOf(request.maxTokens, request.temperature) shouldBe listOf(TOKENS, WARMTH)
        listOf(request.systemPrompt, request.stopSequences) shouldBe listOf("Be kind.", listOf("x"))
        request.preferences shouldBe objectOf("""{"speedPriority":1}""")
        listOf(request.server, request.subject, request.caller) shouldBe listOf("notes", ECHO, Caller.ANONYMOUS)
        request.toString() shouldBe "SamplingRequest(\"notes\", 3 messages)"
    }

    test("a list that asks for something is none") {
        val site = Site.modern { on(LIST) { asked -> asked.result(asking(ASKING_FORM)) } }
        site.connected({ answers { forms = accepting } }) { connection ->
            connection.tools().failure() shouldBe RemoteFailure.Unsupported
        }
    }

    test("a model need not say why it stopped") {
        val site = siteOf(sampling("""{"maxTokens":1,"messages":[]}"""))
        site.connected({
            answers { sampling = SamplingHandler { SamplingResult(content = Content.Text("Hello"), model = "m") } }
        }) { connection -> connection.call(ECHO).value() }
        val content = """{"type":"text","text":"Hello"}"""
        site.last(CALL).answers() shouldBe objectOf("""{"s":{"role":"assistant","content":$content,"model":"m"}}""")
    }

    test("a model that says nothing ends the call, and so does a request it cannot answer") {
        val message = """{"role":"user","content":{"type":"text","text":"Hi"}}"""
        val table = listOf(
            """{"maxTokens":1,"messages":[$message]}""" to RemoteFailure.Unanswered,
            """{"maxTokens":0,"messages":[$message]}""" to RemoteFailure.Unsupported,
            """{"maxTokens":[],"messages":[$message]}""" to RemoteFailure.Unsupported,
            """{"maxTokens":"a","messages":[$message]}""" to RemoteFailure.Unsupported,
            """{"maxTokens":1,"messages":[$message],"tools":[]}""" to RemoteFailure.Unsupported,
            """{"maxTokens":1,"messages":[1]}""" to RemoteFailure.Unsupported,
            """{"maxTokens":1}""" to RemoteFailure.Unsupported,
        )
        table.forEach { [params, failure] ->
            siteOf(sampling(params)).connected({ answers { sampling = SamplingHandler { null } } }) { connection ->
                connection.call(ECHO).failure() shouldBe failure
            }
        }
    }

    test("an application hears of a question it did not answer") {
        val events = eventsOf(count = 2) { bus ->
            siteOf(sampling("""{"maxTokens":1,"messages":[]}""")).connected({
                events = bus
                answers { sampling = SamplingHandler { null } }
            }) { connection -> connection.call(ECHO).failure() shouldBe RemoteFailure.Unanswered }
        }
        events.last() shouldBe "Asked(notes, Sampling, isAnswered=false)"
    }

    test("a server learns where the application works") {
        val asked = """"r":{"method":"roots/list"}"""
        val site = siteOf(asked)
        val roots = listOf(Root(uri = "file:///a", name = "A"), Root("file:///b"))
        site.connected({ answers { this.roots = RootSource { roots } } }) { connection ->
            connection.call(ECHO).value()
        }
        site.last(CALL).answers() shouldBe
            objectOf("""{"r":{"roots":[{"uri":"file:///a","name":"A"},{"uri":"file:///b"}]}}""")
        siteOf(asked).connected({ answers { this.roots = RootSource { error("gone") } } }) { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.Unanswered
        }
    }

    test("too many open questions are not answered") {
        val site = siteOf(ASKING_FORM)
        site.connected({
            answers {
                maxOpen = 1
                forms = QuestionHandler { question ->
                    delay(1.milliseconds)
                    accepting.answer(question)
                }
            }
        }) { connection -> connection.call(ECHO).value() }
        site.count(CALL) shouldBe 2
    }

    test("a resource that needed an answer is not kept for the next one") {
        val contents = """"contents":[{"uri":"$NOTE","text":"b"}],"ttlMs":60000,"cacheScope":"private""""
        val site = Site.modern {
            on(READ) { asked ->
                val question = asking(ASKING_FORM).takeIf { asked.answers() == null }
                asked.result(question ?: """{"resultType":"complete",$contents}""")
            }
        }
        site.connected({ answers { forms = accepting } }) { connection ->
            repeat(ROUNDS) { connection.read(NOTE).value() }
        }
        site.count(READ) shouldBe ROUNDS * 2
    }
})
