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

package com.davils.kapi.mcp.testing.server

import com.davils.kapi.mcp.client.Connection
import com.davils.kapi.mcp.client.LineReceiver
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.connection
import com.davils.kapi.mcp.client.question.QuestionHandler
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.failureOrNull
import com.davils.kore.core.outcome.getOrNull
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.time.Duration.Companion.milliseconds

private const val ECHO: String = "echo"

private const val CALL: String = "tools/call"

private const val FAKE: String = "fake"

private const val NOTES: String = "notes"

private const val HELLO: String = "hello"

private const val OLDER: String = "2025-11-25"

private const val UNKNOWN: Int = -32_601

private const val TOOL: String = """{"name":"$ECHO","inputSchema":{"type":"object"}}"""

private const val FORM: String =
    """{"message":"Which name?","requestedSchema":{"type":"object","properties":{"name":{"type":"string"}}}}"""

private fun echoing(configure: FakeServerBuilder.() -> Unit = {}): FakeServer = fakeServer {
    tools(TOOL)
    answers(HELLO)
    configure()
}

private suspend fun Connection.echoed(): Outcome<*, RemoteFailure> = call(ECHO, JsonObject(emptyMap()))

class FakeServerTest : FunSpec({
    test("a server introduces itself, lists its tools and answers") {
        listOf("2026-07-28", OLDER).forEach { spoken ->
            val server = echoing {
                name = NOTES
                version = "3"
                instructions = "Be brief."
                protocolVersion = spoken
            }
            val connection = connection(server, name = FAKE)

            val details = connection.open().getOrNull()
            listOf(details?.name, details?.version, details?.instructions) shouldBe listOf(NOTES, "3", "Be brief.")
            details?.protocolVersion shouldBe spoken
            connection.echoed() shouldBe Outcome.Success(ToolResult.text(HELLO))
            server.isOpen shouldBe true
            connection.close()
            server.isOpen shouldBe false
            server.requestsOf(CALL).single().params["name"] shouldBe JsonPrimitive(ECHO)
            server.toString() shouldContain NOTES
        }
    }

    test("what the test does not say is refused, and a refusal says what the test wants") {
        val server = fakeServer {
            tools(TOOL)
            on(CALL) { FakeAnswer.Refusal(code = -32_000, message = "busy", data = JsonPrimitive("later")) }
        }
        val connection = connection(server, name = FAKE)

        connection.echoed() shouldBe
            Outcome.Failure(RemoteFailure.Refused(code = -32_000, message = "busy", data = JsonPrimitive("later")))
        val resources = connection.resources()
        resources.failureOrNull().shouldBeInstanceOf<RemoteFailure.Refused>().code shouldBe UNKNOWN
        connection.close()
    }

    test("a server that says nothing runs into the time limit") {
        val server = echoing { on(CALL) { FakeAnswer.Silence } }
        val connection = connection(server, name = FAKE) { callTimeout = 50.milliseconds }

        connection.echoed() shouldBe Outcome.Failure(RemoteFailure.TimedOut)
        connection.close()
    }

    test("a server asks back within a call") {
        val server = CompletableDeferred<FakeServer>()
        val said = CompletableDeferred<JsonObject>()
        server.complete(
            echoing {
                protocolVersion = OLDER
                on(CALL) {
                    said.complete(server.await().ask("elicitation/create", Json.parseToJsonElement(FORM).jsonObject))
                    FakeAnswer.result("""{"content":[{"type":"text","text":"asked"}]}""")
                }
            },
        )
        val connection = connection(server.await(), name = FAKE) {
            answers { forms = QuestionHandler { InputAnswer.Declined } }
        }

        connection.echoed() shouldBe Outcome.Success(ToolResult.text("asked"))
        said.await()["result"] shouldBe JsonObject(mapOf("action" to JsonPrimitive("decline")))
        connection.close()
    }

    test("a question nobody answers ends with whoever asked it") {
        val server = fakeServer()
        val asked = CompletableDeferred<String>()
        server.open(
            object : LineReceiver {
                override suspend fun receive(message: String) {
                    asked.complete(message)
                }

                override suspend fun ended() = Unit
            },
        )

        withTimeoutOrNull(50.milliseconds) { server.ask("roots/list") } shouldBe null
        asked.await() shouldBe """{"jsonrpc":"2.0","id":"fake-1","method":"roots/list","params":{}}"""
        server.send("""{"jsonrpc":"2.0","id":"fake-1","result":{}}""")
    }

    test("a server that ends is opened again") {
        val server = echoing()
        val connection = connection(server, name = FAKE)

        connection.echoed() shouldBe Outcome.Success(ToolResult.text(HELLO))
        server.say("no message")
        server.end()
        server.isOpen shouldBe false
        server.end()
        connection.echoed() shouldBe Outcome.Success(ToolResult.text(HELLO))
        server.requestsOf("server/discover").size shouldBe 2
        connection.close()
    }

    test("a server tells what it wants to whoever listens") {
        val heard = mutableListOf<String>()
        val server = fakeServer()
        server.tell("notifications/lost")
        server.open(
            object : LineReceiver {
                override suspend fun receive(message: String) {
                    heard += message
                }

                override suspend fun ended() = Unit
            },
        )
        server.tell("notifications/message", JsonObject(mapOf("level" to JsonPrimitive("info"))))
        server.send("""{"jsonrpc":"2.0","id":"nobody","result":{}}""")
        server.send("""{"jsonrpc":"2.0","result":{}}""")
        server.send("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")

        heard shouldBe listOf("""{"jsonrpc":"2.0","method":"notifications/message","params":{"level":"info"}}""")
        val note = server.requests.single()
        note.id shouldBe null
        note.toString() shouldBe "FakeRequest(notifications/initialized, id=none)"
    }

    test("an answer is an object and shows no content") {
        shouldThrow<IllegalArgumentException> { FakeAnswer.result("[]") }
        FakeAnswer.result("""{"a":"secret"}""").toString() shouldBe "Result([a])"
        FakeAnswer.Refusal(code = 1, message = "secret").toString() shouldBe "Refusal(1)"
        FakeRequest(CALL, JsonObject(emptyMap()), JsonPrimitive(1)).toString() shouldBe "FakeRequest(tools/call, id=1)"
    }
})
