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

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.server.ServerProfileBuilder
import com.davils.kapi.mcp.server.fixture.ECHO
import com.davils.kapi.mcp.server.fixture.GREET
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.NOTE
import com.davils.kapi.mcp.server.fixture.Visitor
import com.davils.kapi.mcp.server.fixture.WAIT
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.messagesOf
import com.davils.kapi.mcp.server.fixture.mounted
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.serverProfile
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

private const val CALL: String = "tools/call"

private const val READ: String = "resources/read"

private const val PROMPT: String = "prompts/get"

private const val DISCOVER: String = "server/discover"

private const val INTERNAL: Int = -32_603

private const val IS_ERROR: String = "isError"

private suspend fun introduced(block: ServerProfileBuilder.() -> Unit, use: suspend (Visitor) -> Unit) {
    val served = endpoint(catalogOf(), serverProfile(name = "notes", version = "1", block = block))
    mounted(served, block = use)
    served.close()
}

private suspend fun Visitor.introduction(): JsonObject = result(stateless(DISCOVER))

class OutcomeTest : FunSpec({
    test("what is leaving takes no calls") {
        val catalog = catalogOf()
        catalog.drain(setOf("t"))
        serve(catalog) { client ->
            val result = client.called(method = CALL, params = """{"name":"$ECHO","arguments":{"text":"a"}}""")
            result.text(IS_ERROR) shouldBe "true"
            result.toString() shouldContain "Try again later"
            client.codeFor(method = READ, params = """{"uri":"$NOTE"}""") shouldBe INTERNAL
            client.codeFor(method = PROMPT, params = """{"name":"$GREET","arguments":{"name":"a"}}""") shouldBe INTERNAL
        }
    }

    test("a call that takes too long is ended") {
        serve(catalogOf { limits { callTimeout = 20.milliseconds } }) { client ->
            val result = client.called(method = CALL, params = """{"name":"$WAIT"}""")
            result.text(IS_ERROR) shouldBe "true"
            result.toString() shouldContain "took too long"
        }
    }

    test("a request names what it is about") {
        serve { client ->
            client.codeFor(method = READ, params = """{"uri":1}""") shouldBe INVALID_PARAMS
            listOf(PROMPT, CALL, "completion/complete").forEach { method ->
                client.codeFor(method, params = "{}") shouldBe INVALID_PARAMS
            }
        }
    }

    test("metadata beyond the limits is refused") {
        val many = List(ContributionLimits.MAX_NODES) { 1 }
        serve { client ->
            val own = objectOf("""{"example/many":$many}""")
            client.codeFor(method = CALL, params = """{"name":"$WAIT"}""", own = own) shouldBe INVALID_PARAMS
        }
    }

    test("progress that is no number is left out") {
        val odd = contribution("o") {
            tool("odd") {
                hints { isReadOnly = true }
                handle { call ->
                    call.context.progress(done = Double.NaN)
                    call.context.progress(done = Double.POSITIVE_INFINITY)
                    call.context.progress(done = 1.0, total = Double.POSITIVE_INFINITY)
                    ToolResult.text("done")
                }
            }
        }
        serve(catalogOf(odd)) { client ->
            val own = objectOf("""{"progressToken":7}""")
            val answers = messagesOf(client.ask(stateless(method = CALL, params = """{"name":"o_odd"}""", own = own)))
            val note = answers.dropLast(1).single()
            note.member("params") shouldBe objectOf("""{"progressToken":7,"progress":1.0}""")
        }
    }

    test("a call goes only as deep as the limits allow, however many servers it passes") {
        serve(catalogOf { limits { callTimeout = 1.minutes } }) { client ->
            val expected = mapOf(0 to "false", ContributionLimits.MAX_CALL_DEPTH + 1 to "true")
            expected.forEach { [depth, isError] ->
                val own = objectOf("""{"com.davils.kapi/depth":$depth}""")
                val params = """{"name":"$ECHO","arguments":{"text":"a"}}"""
                val result = client.result(stateless(method = CALL, params = params, own = own))
                result.text(IS_ERROR) shouldBe isError
            }
        }
    }

    context("an introduction") {
        test("has the instructions of the contributions alone when the profile has none") {
            introduced(block = { }) { client -> client.introduction().text("instructions") shouldBe "Notes are short." }
        }

        test("leaves out those of the contributions on request") {
            introduced(block = { hasContributedInstructions = false }) { client ->
                client.introduction().containsKey("instructions") shouldBe false
            }
        }

        test("may be kept by everyone") {
            val block: ServerProfileBuilder.() -> Unit = {
                isShared = true
                timeToLive = 1.minutes
            }
            introduced(block) { client ->
                listOf(client.introduction(), client.result(stateless("tools/list"))).forEach { result ->
                    result.text("cacheScope") shouldBe "public"
                    result.text("ttlMs") shouldBe "60000"
                }
            }
        }
    }
})
