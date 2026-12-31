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

import com.davils.kapi.mcp.core.approval.ApprovalDecision
import com.davils.kapi.mcp.core.approval.ApprovalGate
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.server.QuestionSettingsBuilder
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.fixture.ADA
import com.davils.kapi.mcp.server.fixture.ASK
import com.davils.kapi.mcp.server.fixture.BAD_REQUEST
import com.davils.kapi.mcp.server.fixture.BOB
import com.davils.kapi.mcp.server.fixture.ECHO
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.TOKENS
import com.davils.kapi.mcp.server.fixture.Visitor
import com.davils.kapi.mcp.server.fixture.Watch
import com.davils.kapi.mcp.server.fixture.answerOf
import com.davils.kapi.mcp.server.fixture.answering
import com.davils.kapi.mcp.server.fixture.asking
import com.davils.kapi.mcp.server.fixture.bearer
import com.davils.kapi.mcp.server.fixture.by
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.code
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.resultOf
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.fixture.tokens
import com.davils.kapi.mcp.server.fixture.within
import com.davils.kapi.mcp.server.serverProfile
import com.davils.krypt.primitive.Crypto
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.minutes

private const val CALL: String = "tools/call"

private const val READ: String = "resources/read"

private const val PROMPT: String = "prompts/get"

private const val ASKING: String = """{"name":"$ASK","arguments":{}}"""

private const val KIND: String = "resultType"

private const val ASKED: String = "input_required"

private const val REQUESTS: String = "inputRequests"

private const val RESPONSES: String = "inputResponses"

private const val STATE: String = "requestState"

private const val IS_ERROR: String = "isError"

private const val GREETING: String = "Hello Ada"

private const val INCAPABLE: Int = -32_021

private const val INTERNAL: Int = -32_603

private const val SURE: String = """{"action":"accept"}"""

private val readings: Map<String, String> =
    mapOf(READ to """{"uri":"note://asking"}""", PROMPT to """{"name":"t_asking"}""")

private fun profileOf(block: QuestionSettingsBuilder.() -> Unit): ServerProfile =
    serverProfile(name = "notes", version = "1") { questions(block) }

private suspend fun Visitor.asked(method: String = CALL, params: String = ASKING): JsonObject =
    result(stateless(method = method, params = params, own = asking))

private suspend fun Visitor.told(method: String, params: String, asked: JsonObject): JsonObject =
    result(stateless(method = method, params = answering(params, asked), own = asking))

private suspend fun Visitor.codeOf(params: String): Int =
    answered(stateless(method = CALL, params = params, own = asking)).code()

class QuestionTest : FunSpec({
    context("a call that needs the user") {
        test("asks, and runs again with the answer and with what it wanted back") {
            serve { client ->
                val asked = client.asked()
                asked.text(KIND) shouldBe ASKED
                asked.within(REQUESTS, "name").text("method") shouldBe "elicitation/create"
                asked.within(REQUESTS, "name", "params").text("message") shouldBe "Which name?"

                val told = client.told(method = CALL, params = ASKING, asked = asked)
                told.text(KIND) shouldBe "complete"
                told.toString() shouldContain GREETING
                told.toString() shouldContain "true"
            }
        }

        test("asks for a resource and for a prompt too") {
            serve { client ->
                readings.forEach { [method, params] ->
                    val asked = client.asked(method = method, params = params)
                    asked.text(KIND) shouldBe ASKED
                    client.told(method = method, params = params, asked = asked).toString() shouldContain GREETING
                }
            }
        }

        test("asks no client that cannot ask") {
            val capabilities = """{"io.modelcontextprotocol/clientCapabilities":{"elicitation":{"url":{}}}}"""
            serve { client ->
                listOf(objectOf("{}"), objectOf(capabilities)).forEach { own ->
                    val response = client.ask(stateless(method = CALL, params = ASKING, own = own))
                    response.status.value shouldBe BAD_REQUEST
                    val answer = answerOf(response)
                    answer.code() shouldBe INCAPABLE
                    answer.within("error", "data") shouldBe
                        objectOf("""{"requiredCapabilities":{"elicitation":{"form":{}}}}""")
                }
            }
        }

        test("asks only so often") {
            serve(profile = profileOf { maxRounds = 1 }) { client ->
                val asked = client.asked()
                val params = answering(params = ASKING, asked = JsonObject(asked))
                val again = JsonObject(objectOf(params) - RESPONSES).toString()
                client.asked(params = again).text(IS_ERROR) shouldBe "true"
            }
            serve(profile = profileOf { maxRounds = 0 }) { client ->
                client.asked().text(IS_ERROR) shouldBe "true"
                readings.forEach { [method, params] ->
                    client.answered(stateless(method = method, params = params, own = asking)).code() shouldBe INTERNAL
                }
            }
        }

        test("takes no answer that is none and passes over one nobody asked for") {
            serve { client ->
                val asked = client.asked()
                val broken = answering(params = ASKING, asked = asked, answer = "1")
                client.codeOf(broken) shouldBe INVALID_PARAMS
                val other = """{"name":"$ASK","arguments":{},"$RESPONSES":{"name":$SURE}}"""
                client.asked(params = other).text(KIND) shouldBe ASKED
                val stray = objectOf(answering(ASKING, asked)) + (RESPONSES to objectOf("""{"x":1}"""))
                client.asked(params = JsonObject(stray).toString()).text(KIND) shouldBe ASKED
            }
        }
    }

    context("what travels through the client") {
        test("is not readable there") {
            serve { client -> client.asked().text(STATE) shouldNotContain "asked" }
        }

        test("belongs to its request alone") {
            serve { client ->
                val asked = client.asked()
                val elsewhere = answering("""{"name":"$ASK","arguments":{"more":1}}""", asked)
                val other = answering("""{"name":"$ECHO","arguments":{"text":"a"}}""", asked)
                val states = listOf("", "%", "AAAA", asked.text(STATE).dropLast(2) + "AA")
                val forged = states.map { state ->
                    answering(ASKING, JsonObject(mapOf(STATE to JsonPrimitive(state))))
                }
                val broken = """{"name":"$ASK","arguments":{},"$STATE":1}"""
                (forged + elsewhere + other + broken).forEach { params ->
                    client.codeOf(params) shouldBe INVALID_PARAMS
                }
            }
        }

        test("belongs to its caller alone") {
            serve(settings = { security(bearer()) }, server = { authorizer(TOKENS, tokens) }) { client ->
                val asked = resultOf(client.ask(stateless(method = CALL, params = ASKING, own = asking)) { by(ADA) })
                val repeated = stateless(method = CALL, params = answering(ASKING, asked), own = asking)
                answerOf(client.ask(repeated) { by(BOB) }).code() shouldBe INVALID_PARAMS
                resultOf(client.ask(repeated) { by(ADA) }).toString() shouldContain GREETING
            }
        }

        test("holds only for a while") {
            val watch = Watch()
            val profile = profileOf {
                clock = watch
                timeout = 2.minutes
            }
            serve(profile = profile) { client ->
                val params = answering(ASKING, client.asked())
                watch.now += 1.minutes
                client.asked(params = params).toString() shouldContain GREETING
                watch.now += 1.minutes
                client.codeOf(params) shouldBe INVALID_PARAMS
            }
        }

        test("is understood by every server with one of its keys") {
            val old = Crypto().keys.generateSecret()
            val new = Crypto().keys.generateSecret()
            serve(profile = profileOf { keys = listOf(old) }) { first ->
                val params = answering(ASKING, first.asked())
                serve(profile = profileOf { keys = listOf(new, old) }) { client ->
                    client.asked(params = params).toString() shouldContain GREETING
                }
                serve(profile = profileOf { keys = listOf(new) }) { client ->
                    client.codeOf(params) shouldBe INVALID_PARAMS
                }
            }
        }
    }

    test("a change the user approves runs, and only once") {
        val runs = mutableListOf<String>()
        val changing = contribution("c") {
            tool("change") {
                handle { call ->
                    runs += call.name
                    ToolResult.text("changed")
                }
            }
        }
        val catalog = catalogOf(changing) { approvalGate = ApprovalGate { ApprovalDecision.AskCaller } }
        val params = """{"name":"c_change"}"""
        serve(catalog) { client ->
            val asked = client.asked(params = params)
            val key = asked.member(REQUESTS).keys.single()
            val given = mapOf(RESPONSES to objectOf("""{"$key":$SURE}"""))
            val state = mapOf(STATE to asked.getValue(STATE))
            val repeated = JsonObject(objectOf(params) + given + state).toString()
            client.asked(params = repeated).toString() shouldContain "changed"
            client.asked(params = repeated).text(IS_ERROR) shouldBe "true"
        }
        runs shouldBe listOf("c_change")
    }
})
