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

import com.davils.kapi.mcp.client.fixture.Asked
import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.DISCOVER
import com.davils.kapi.mcp.client.fixture.DONE
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.INITIALIZE
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.READING
import com.davils.kapi.mcp.client.fixture.STATELESS
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.discovered
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.toolNames
import com.davils.kapi.mcp.client.fixture.toolOf
import com.davils.kapi.mcp.client.fixture.toolsOf
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.runtime.core.destination.destinationPolicy
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.io.IOException
import kotlin.time.Duration.Companion.milliseconds

private const val LARGE: Int = 4_096

private const val ASKED: Int = 3

private val STATUSES: List<Int> = listOf(200, 400, 404, 500)

private const val UNKNOWN: String = "The answer is of a type the protocol does not have"

private const val NO_ANSWER: String = "The answer is no message that answers the question"

private fun doneWith(text: String): String = DONE.replace(oldValue = "done", newValue = text)

private suspend fun failureOf(served: Served): RemoteFailure =
    Site.modern { on(CALL) { served } }.connected { connection -> connection.call(ECHO).failure() }

private const val QUESTION: String = """{"a":{"method":"elicitation/create"}}"""

class FailureTest : FunSpec({
    test("a question that does no harm is asked again when the server is busy") {
        val site = Site.modern {
            on(LIST) { asked ->
                Served(status = 503).takeIf { count(LIST) < ASKED } ?: asked.result(toolsOf(toolOf()))
            }
        }
        site.connected { connection -> connection.toolNames() shouldBe listOf(ECHO) }
        site.count(LIST) shouldBe ASKED
    }

    test("a question is asked again only as often as the limits allow") {
        val site = Site.modern { on(LIST) { Served(status = 503) } }
        site.connected({ limits { maxRepeats = 1 } }) { connection ->
            connection.tools().failure() shouldBe RemoteFailure.Rejected(status = 503)
        }
        site.count(LIST) shouldBe 2
    }

    test("a call is made twice only if the server is trusted and says it does no harm") {
        val expected = mapOf((false to READING) to 1, (true to "") to 1, (true to READING) to 2)
        expected.forEach { [case, calls] ->
            val [isBelieved, hints] = case
            val site = Site.modern {
                on(LIST) { asked -> asked.result(toolsOf(toolOf(more = hints))) }
                on(CALL) { asked -> Served(status = 502).takeIf { isFirst(asked) } ?: asked.result(DONE) }
            }
            site.connected({ isTrusted = isBelieved }) { connection -> connection.call(ECHO) }
            site.count(CALL) shouldBe calls
        }
    }

    test("what the server answers is named") {
        failureOf(Served(status = 500)) shouldBe RemoteFailure.Rejected(status = 500)
        failureOf(Served.MISSING) shouldBe RemoteFailure.Rejected(status = 404)
        failureOf(Served(body = "nonsense")) shouldBe RemoteFailure.Malformed(NO_ANSWER)
        failureOf(Served(status = 302, headers = mapOf("Location" to "https://other.example.com/"))) shouldBe
            RemoteFailure.Rejected(status = 302)
    }

    test("an answer with a status that says otherwise does not count") {
        val site = Site.modern { on(CALL) { asked -> asked.result(DONE).copy(status = 500) } }
        site.connected { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.Rejected(status = 500)
        }
    }

    test("a refusal of the protocol is passed on, whatever its status") {
        STATUSES.forEach { code ->
            val site = Site.modern {
                on(CALL) { asked -> asked.refusal(code = -32_602, message = "Unknown tool", status = code) }
            }
            site.connected { connection ->
                connection.call(ECHO).failure() shouldBe RemoteFailure.Refused(code = -32_602, message = "Unknown tool")
            }
        }
    }

    test("an answer the client cannot use is a failure") {
        val answers = mapOf(
            """{"resultType":"input_required","inputRequests":$QUESTION}""" to RemoteFailure.Unsupported,
            """{"resultType":"other"}""" to RemoteFailure.Malformed(UNKNOWN),
            """{"resultType":1}""" to RemoteFailure.Malformed(UNKNOWN),
        )
        answers.forEach { [answer, failure] ->
            Site.modern { on(CALL) { asked -> asked.result(answer) } }.connected { connection ->
                connection.call(ECHO).failure() shouldBe failure
            }
        }
    }

    test("an answer that is too large is not read") {
        val text = "x".repeat(LARGE)
        val answers = listOf<(Asked) -> Served>(
            { asked -> asked.result(doneWith(text)) },
            { asked -> Served.stream(asked.last(doneWith(text))) },
        )
        answers.forEach { answer ->
            val site = Site.modern { on(CALL) { asked -> answer(asked) } }
            site.connected({ limits { maxMessageBytes = LARGE } }) { connection ->
                val failure = connection.call(ECHO).failure()
                failure.shouldBeInstanceOf<RemoteFailure.Malformed>()
            }
        }
    }

    test("an answer that does not say what it is counts as one message") {
        listOf(null, "", "nonsense").forEach { type ->
            val site = Site.modern { on(CALL) { asked -> asked.result(DONE).copy(type = type) } }
            site.connected { connection -> connection.call(ECHO).value() shouldBe ToolResult.text("done") }
        }
    }

    test("a server of a version nobody knows is not supported") {
        val site = Site.modern {
            on(DISCOVER) { asked -> asked.result(discovered().replace(oldValue = STATELESS, newValue = "2031-01-01")) }
        }
        site.connected { connection -> connection.open().failure() shouldBe RemoteFailure.Unsupported }
    }

    test("a server on the machine is reached only where the connection may go there") {
        val site = Site.modern(RemoteEndpoint.Http("http://127.0.0.1/mcp"))
        val local = destinationPolicy {
            schemes = setOf("http")
            hosts = setOf("127.0.0.1")
        }
        site.connected { connection ->
            val failure = connection.open().failure()
            failure.shouldBeInstanceOf<RemoteFailure.Unreachable>()
        }
        site.asked.size shouldBe 0
        site.connected({ destinations = local }) { connection -> connection.open().value() }
        site.asked.size shouldBe 1
    }

    test("a server that is not there or does not answer is a failure") {
        val missing = Site.modern { on(DISCOVER) { throw IOException("refused") } }
        missing.connected { connection ->
            val failure = connection.open().failure()
            failure.shouldBeInstanceOf<RemoteFailure.Unreachable>()
        }
        val silent = Site.modern {
            on(DISCOVER) { awaitCancellation() }
            on(INITIALIZE) { awaitCancellation() }
        }
        silent.connected({
            probeTimeout = 30.milliseconds
            openTimeout = 30.milliseconds
        }) { connection -> connection.open().failure() shouldBe RemoteFailure.TimedOut }
    }

    test("a call that takes too long is given up") {
        val site = Site.modern { on(CALL) { awaitCancellation() } }
        site.connected({ callTimeout = 30.milliseconds }) { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.TimedOut
        }
    }

    test("a client may be tuned") {
        val site = Site.modern()
        val tuned = mutableListOf<String?>()
        site.connected({ calls { tuned += name } }) { connection -> connection.open().value() }
        tuned shouldBe listOf("mcp")
    }
})
