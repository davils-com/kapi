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

import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.DONE
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.ELICIT
import com.davils.kapi.mcp.client.fixture.INITIALIZE
import com.davils.kapi.mcp.client.fixture.LINE
import com.davils.kapi.mcp.client.fixture.PAGE
import com.davils.kapi.mcp.client.fixture.Program
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.accepting
import com.davils.kapi.mcp.client.fixture.declining
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.question.QuestionHandler
import com.davils.kapi.mcp.client.question.ServerQuestion
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.ToolResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

private const val RESULT: String = "result"

private const val ERROR: String = "error"

private const val PARAMS: String = """{"message":"Who?","requestedSchema":{"type":"object","properties":{}}}"""

private const val FIRST: Int = 71

private const val SECOND: Int = 72

private const val LAST: Int = 73

private const val LINK_REQUIRED: Int = -32_042

private fun requestOf(id: Int, params: String = PARAMS, method: String = ELICIT): String =
    """{"jsonrpc":"2.0","id":$id,"method":"$method","params":$params}"""

private fun Program.said(id: Int, member: String): JsonElement? {
    val answer = asked.last { asked -> asked.id == JsonPrimitive(id) && asked.method == LINE }
    return answer.json[member]
}

class OlderQuestionTest : FunSpec({
    test("an older server asks while its call is open") {
        val seen = mutableListOf<ServerQuestion>()
        val program = Program.older {
            say(requestOf(id = FIRST))
            say(requestOf(id = SECOND, params = """{"mode":"url","message":"Visit","url":"$PAGE"}"""))
            DONE
        }
        val answered = CompletableDeferred<Unit>()
        val connection = program.connected {
            answers {
                forms = QuestionHandler { question ->
                    seen += question
                    answered.complete(Unit)
                    accepting.answer(question)
                }
            }
        }
        connection.call(ECHO).value() shouldBe ToolResult.text("done")
        answered.await()
        connection.close()
        seen.map { question -> question.subject to question.caller } shouldBe listOf(null to null)
    }

    test("an older server gets what the application said, or that it does not answer") {
        val answers = CompletableDeferred<Unit>()
        val program = Program.older { DONE }
        program.onAnswer(JsonPrimitive(LAST)) { answers.complete(Unit) }
        val connection = program.connected { answers { forms = accepting } }
        connection.open().value()
        program.say(requestOf(id = FIRST, method = "roots/list"))
        program.say(requestOf(id = SECOND, params = """{"mode":"url","message":"Visit","url":"$PAGE"}"""))
        program.say(requestOf(id = LAST))
        answers.await()
        program.said(id = LAST, member = RESULT) shouldBe objectOf("""{"action":"accept","content":{"name":"Ada"}}""")
        connection.close()
    }

    test("an older server over HTTP asks on the stream of the session, which is open before the first call") {
        val answers = CompletableDeferred<Unit>()
        val question = "data: " + requestOf(id = FIRST)
        val site = Site.older {
            on("GET") { Served.stream(question).takeIf { count("GET") == 1 } ?: Served(status = 405) }
            on("POST") {
                answers.complete(Unit)
                Served.TAKEN
            }
            on(CALL) { asked ->
                answers.await()
                asked.result(DONE)
            }
        }
        site.connected({ answers { forms = accepting } }) { connection ->
            connection.call(ECHO).value() shouldBe ToolResult.text("done")
            connection.close()
        }
        val given = site.last("POST")
        given.json[RESULT] shouldBe objectOf("""{"action":"accept","content":{"name":"Ada"}}""")
        given.id shouldBe JsonPrimitive(FIRST)
    }

    test("an older server without such a stream is used all the same, and one nobody answers is not asked for it") {
        val table = listOf<Pair<QuestionHandler?, Int>>(accepting to 1, null to 0)
        table.forEach { [handler, times] ->
            val site = Site.older { on("GET") { Served(status = 405) } }
            site.connected({ answers { forms = handler } }) { connection ->
                connection.call(ECHO).value() shouldBe ToolResult.text("done")
                connection.close()
            }
            site.count("GET") shouldBe times
        }
    }

    test("an older server learns what the application answers") {
        val program = Program.older { DONE }
        val connection = program.connected {
            answers {
                forms = accepting
                isPassingOn = true
            }
        }
        connection.open().value()
        val greeting = program.asked.first { asked -> asked.method == INITIALIZE }
        greeting.params["capabilities"] shouldBe objectOf("""{"elicitation":{"form":{}}}""")
    }

    test("an older server that needs a visit first is asked again after it") {
        val asked = """{"elicitations":[{"mode":"url","elicitationId":"e","message":"Visit","url":"$PAGE"}]}"""
        val refusal = """{"code":$LINK_REQUIRED,"message":"visit","data":$asked}"""
        val table = listOf(accepting to 2, declining to 1, null to 1)
        val endless = Program { question ->
            val refused = """{"jsonrpc":"2.0","id":${question.id},"$ERROR":$refusal}"""
            refused.takeIf { question.method == CALL } ?: Program.answerOf(question)
        }
        val stubborn = endless.connected {
            answers {
                links = accepting
                maxRounds = 1
            }
        }
        val failure = stubborn.call(ECHO).failure()
        failure.shouldBeInstanceOf<RemoteFailure.Refused>()
        endless.methods().count { method -> method == CALL } shouldBe 2
        table.forEach { [handler, count] ->
            val program = Program { question ->
                val calls = methods().count { method -> method == CALL }
                val refused = """{"jsonrpc":"2.0","id":${question.id},"$ERROR":$refusal}"""
                refused.takeIf { question.method == CALL && calls == 1 } ?: Program.answerOf(question)
            }
            val connection = program.connected { answers { links = handler } }
            val outcome = connection.call(ECHO)
            if (count == 1) outcome.failure().shouldBeInstanceOf<RemoteFailure.Refused>()
            program.methods().count { method -> method == CALL } shouldBe count
        }
    }

    test("a server that asks too much at once gets no answer to the rest") {
        val busy = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val refused = CompletableDeferred<Unit>()
        val program = Program.older { DONE }
        program.onAnswer(JsonPrimitive(SECOND)) { refused.complete(Unit) }
        val connection = program.connected {
            answers {
                maxOpen = 1
                forms = QuestionHandler {
                    busy.complete(Unit)
                    release.await()
                    InputAnswer.Declined
                }
            }
        }
        connection.open().value()
        coroutineScope {
            program.say(requestOf(id = FIRST))
            busy.await()
            program.say(requestOf(id = SECOND))
            refused.await()
            release.complete(Unit)
        }
        program.said(id = SECOND, member = ERROR) shouldBe
            objectOf("""{"code":-32603,"message":"Too many questions are open"}""")
        connection.close()
    }
})
