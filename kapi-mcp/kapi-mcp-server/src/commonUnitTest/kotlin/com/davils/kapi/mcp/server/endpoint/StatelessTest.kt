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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.server.fixture.ASK
import com.davils.kapi.mcp.server.fixture.COUNT
import com.davils.kapi.mcp.server.fixture.DELETE
import com.davils.kapi.mcp.server.fixture.ECHO
import com.davils.kapi.mcp.server.fixture.FAIL
import com.davils.kapi.mcp.server.fixture.GREET
import com.davils.kapi.mcp.server.fixture.HIDDEN_DETAIL
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.NOTE
import com.davils.kapi.mcp.server.fixture.OK
import com.davils.kapi.mcp.server.fixture.STATELESS
import com.davils.kapi.mcp.server.fixture.WHOAMI
import com.davils.kapi.mcp.server.fixture.Waiting
import com.davils.kapi.mcp.server.fixture.answerOf
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.code
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.messagesOf
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.fixture.toolsOf
import com.davils.kapi.mcp.server.fixture.within
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

private const val CALL: String = "tools/call"

private const val LIST: String = "tools/list"

private const val READ: String = "resources/read"

private const val PROMPT: String = "prompts/get"

private const val COUNTING: String = """{"name":"$COUNT"}"""

private const val ERROR: String = "error"

private const val IS_ERROR: String = "isError"

private const val TEXT: String = "text"

private const val MANY: Int = 250

private fun namesOf(result: JsonObject, member: String): List<String> =
    result.getValue(member).jsonArray.map { entry -> entry.jsonObject.text("name") }

private fun onlyIn(result: JsonObject, member: String): JsonObject {
    val entries = result.getValue(member).jsonArray
    return entries.single().jsonObject
}

private fun textIn(result: JsonObject): String =
    result.getValue("content").jsonArray.joinToString { entry -> entry.jsonObject.text(TEXT) }

class StatelessTest : FunSpec({
    context("without a session") {
        test("the server says what it is and speaks") {
            serve { client ->
                val result = client.result(stateless("server/discover"))
                result.getValue("supportedVersions").jsonArray shouldContain JsonPrimitive(STATELESS)
                result.member("capabilities").keys shouldBe setOf("tools", "resources", "prompts", "completions")
                result.text("instructions") shouldBe "Be brief.\n\nNotes are short."
                result.text("resultType") shouldBe "complete"
                result.text("ttlMs") shouldBe "0"
                result.text("cacheScope") shouldBe "private"
            }
        }

        test("a list says how long it holds and goes on where it ended") {
            val many = contribution("m") {
                repeat(MANY) { index -> tool("tool$index") { handle { ToolResult.text("done") } } }
            }
            serve(catalogOf(many)) { client ->
                val first = client.result(stateless(LIST))
                val second = client.called(method = LIST, params = """{"cursor":"${first.text("nextCursor")}"}""")
                val third = client.called(method = LIST, params = """{"cursor":"${second.text("nextCursor")}"}""")
                val names = listOf(first, second, third).flatMap { page -> namesOf(page, "tools") }
                names shouldHaveSize MANY
                names shouldBe names.sorted()
                names.toSet() shouldHaveSize MANY
                third["nextCursor"].shouldBeNull()
                first.text("cacheScope") shouldBe "private"
            }
        }

        test("a cursor of another server is refused") {
            serve { client ->
                client.codeFor(method = LIST, params = """{"cursor":"%"}""") shouldBe INVALID_PARAMS
                client.codeFor(method = LIST, params = """{"cursor":1}""") shouldBe INVALID_PARAMS
            }
        }

        test("everything else is listed too") {
            serve { client ->
                namesOf(client.result(stateless("resources/list")), "resources") shouldContain "today"
                namesOf(client.result(stateless("resources/templates/list")), "resourceTemplates") shouldBe listOf(
                    "day",
                )
                namesOf(client.result(stateless("prompts/list")), "prompts") shouldContain GREET
            }
        }

        test("a tool answers in a stream") {
            serve { client ->
                val response = client.ask(
                    stateless(method = CALL, params = """{"name":"$ECHO","arguments":{"text":"hi"}}"""),
                )
                response.status.value shouldBe OK
                response.headers["Content-Type"].orEmpty() shouldContain "text/event-stream"
                response.headers["X-Accel-Buffering"] shouldBe "no"
                val result = answerOf(response).member("result")
                textIn(result) shouldBe "hi"
                result.text(IS_ERROR) shouldBe "false"
                result.text("resultType") shouldBe "complete"
            }
        }

        test("progress comes before the result, only forward and only on request") {
            val own = objectOf("""{"progressToken":"p"}""")
            serve { client ->
                val asked = messagesOf(client.ask(stateless(method = CALL, params = COUNTING, own = own)))
                val notes = asked.dropLast(1).map { note -> note.member("params") }
                notes.map { note -> note.text("progress").toDouble() } shouldContainExactly listOf(1.0, 2.0)
                notes.first().text("message") shouldBe "half"
                notes.map { note -> note.text("progressToken") }.toSet() shouldBe setOf("p")
                val result = asked.last().member("result")
                result.member("structuredContent") shouldBe objectOf("""{"done":2}""")
                textIn(result) shouldBe """{"done":2}"""
                messagesOf(client.ask(stateless(method = CALL, params = COUNTING))) shouldHaveSize 1
            }
        }

        test("what a model can correct is a result, what it cannot is a failure") {
            serve { client ->
                val wrong = client.called(method = CALL, params = """{"name":"$ECHO","arguments":{}}""")
                wrong.text(IS_ERROR) shouldBe "true"
                textIn(wrong) shouldContain "The arguments are not valid"
                client.codeFor(method = CALL, params = """{"name":"t_none"}""") shouldBe INVALID_PARAMS
                client.codeFor(method = CALL, params = """{"name":"$ECHO","arguments":[]}""") shouldBe INVALID_PARAMS
            }
        }

        test("a failure of a tool stays inside") {
            serve { client ->
                val result = client.called(method = CALL, params = """{"name":"$FAIL"}""")
                result.text(IS_ERROR) shouldBe "true"
                result.toString() shouldNotContain HIDDEN_DETAIL
            }
        }

        test("a change without anyone to approve it does not run") {
            serve { client ->
                val result = client.called(method = CALL, params = """{"name":"$DELETE"}""")
                result.text(IS_ERROR) shouldBe "true"
                textIn(result) shouldContain "nobody is there to give it"
            }
        }

        test("the caller is as the client says, and nobody more") {
            serve { client ->
                val result = client.called(method = CALL, params = """{"name":"$WHOAMI"}""")
                textIn(result) shouldBe """Caller(principal=none, clientName="probe")"""
            }
        }

        test("a resource is read, by its URI or by a template") {
            serve { client ->
                val fixed = client.called(method = READ, params = """{"uri":"$NOTE"}""")
                onlyIn(fixed, "contents").text(TEXT) shouldBe "Buy milk"
                fixed.text("ttlMs") shouldBe "0"
                val matched = client.called(method = READ, params = """{"uri":"note://day/monday"}""")
                onlyIn(matched, "contents").text(TEXT) shouldBe "Note of monday"
            }
        }

        test("a resource that is not there is named") {
            serve { client ->
                listOf("note://none", "note://day/missing").forEach { uri ->
                    val named = """{"uri":"$uri"}"""
                    val answer = client.answered(stateless(method = READ, params = named))
                    answer.code() shouldBe INVALID_PARAMS
                    answer.within(ERROR, "data") shouldBe objectOf(named)
                }
            }
        }

        test("a prompt is rendered with its arguments") {
            serve { client ->
                val result = client.called(method = PROMPT, params = """{"name":"$GREET","arguments":{"name":"Ada"}}""")
                val message = onlyIn(result, "messages")
                message.member("content").text(TEXT) shouldBe "Hello Ada"
                message.text("role") shouldBe "user"
                client.codeFor(method = PROMPT, params = """{"name":"$GREET"}""") shouldBe INVALID_PARAMS
                client.codeFor(method = PROMPT, params = """{"name":"none"}""") shouldBe INVALID_PARAMS
            }
        }

        test("values are suggested") {
            val reference = """{"type":"ref/resource","uri":"note://day/{day}"}"""
            serve { client ->
                val result = client.called(
                    method = "completion/complete",
                    params = """{"ref":$reference,"argument":{"name":"day","value":"mon"}}""",
                )
                result.member("completion")["values"] shouldBe JsonArray(listOf(JsonPrimitive("monday")))
                val unknown = client.answered(
                    stateless(
                        method = "completion/complete",
                        params = """{"ref":{"type":"ref/prompt","name":"x"},"argument":{"name":"a","value":""}}""",
                    ),
                )
                unknown.code() shouldBe INVALID_PARAMS
            }
        }

        test("a call that needs the user says so") {
            serve { client ->
                client.result(stateless(method = CALL, params = """{"name":"$ASK"}""")).text(IS_ERROR) shouldBe "true"
                client.answered(stateless(method = READ, params = """{"uri":"note://asking"}"""))[ERROR] shouldBe
                    client.answered(stateless(method = PROMPT, params = """{"name":"t_asking"}"""))[ERROR]
            }
        }

        test("a client that leaves cancels its call") {
            val waiting = Waiting()
            serve(catalogOf(toolsOf(waiting))) { client ->
                val asked = launchedIn(client, waiting)
                asked.cancel()
                waiting.cancelled.await()
            }
        }
    }
})
