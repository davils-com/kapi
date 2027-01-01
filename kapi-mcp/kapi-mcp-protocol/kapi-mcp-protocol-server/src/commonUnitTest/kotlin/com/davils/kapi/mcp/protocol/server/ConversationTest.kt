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

package com.davils.kapi.mcp.protocol.server

import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.kapi.mcp.protocol.server.fixture.HANDSHAKE
import com.davils.kapi.mcp.protocol.server.fixture.Hanging
import com.davils.kapi.mcp.protocol.server.fixture.failure
import com.davils.kapi.mcp.protocol.server.fixture.notes
import com.davils.kapi.mcp.protocol.server.fixture.objectOf
import com.davils.kapi.mcp.protocol.server.fixture.talking
import com.davils.kapi.mcp.protocol.server.fixture.value
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val DISCOVER: String = "server/discover"

private const val METHOD: String = "tools/list"

private const val SECRET: String = "secret"

private const val METHOD_NOT_FOUND: Int = -32_601

private const val INTERNAL: Int = -32_603

private const val OLDER: String =
    """{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"a","version":"1"}}"""

private const val OWN_CODE: Int = -32_010

private val nothing: JsonObject = JsonObject(emptyMap())

private val unknown: Service = Service { _, _ -> Outcome.Failure(ProtocolFailure(METHOD_NOT_FOUND, "none")) }

private const val ELICIT: String = "elicitation/create"

private const val SCHEMA: String = """{"type":"object","properties":{"a":{"type":"string"}}}"""

private val question: InputQuestion =
    InputQuestion(ELICIT, objectOf("""{"mode":"form","message":"Which?","requestedSchema":$SCHEMA}"""))

class ConversationTest : FunSpec({
    context("a handshake") {
        test("introduces the server and settles the version") {
            talking(service = unknown) {
                conversation.version shouldBe null
                ask(
                    method = "initialize",
                    params = objectOf(OLDER),
                )
                val result = answer().outcome.value()
                result["protocolVersion"] shouldBe JsonPrimitive("2025-06-18")
                result["serverInfo"] shouldBe objectOf("""{"name":"notes","version":"1.0"}""")
                result["capabilities"] shouldBe objectOf("""{"tools":{}}""")
                result["instructions"] shouldBe JsonPrimitive("Be brief.")
                conversation.version shouldBe "2025-06-18"
            }
        }

        test("tells the service who asks") {
            val seen = CompletableDeferred<ClientLine>()
            val service = Service { _, client ->
                seen.complete(client)
                Outcome.Success(nothing)
            }
            talking(service = service) {
                greet()
                ask(METHOD)
                answer().outcome.value() shouldBe nothing
                val client = seen.await()
                client.client shouldBe Party(name = "probe", version = "1", title = "Probe")
                client.version shouldBe HANDSHAKE
                client.capabilities shouldBe objectOf("""{"elicitation":{"form":{}},"sampling":{},"roots":{}}""")
            }
        }
    }

    context("a request without a handshake") {
        test("brings its own client") {
            val seen = CompletableDeferred<ClientLine>()
            val service = Service { request, client ->
                seen.complete(client)
                Outcome.Success(objectOf("""{"method":"${request.method}"}"""))
            }
            talking(service = service) {
                askStateless(METHOD)
                val result = answer().outcome.value()
                result["method"] shouldBe JsonPrimitive(METHOD)
                result["resultType"] shouldBe JsonPrimitive("complete")
                val client = seen.await()
                client.client shouldBe Party(name = "modern", version = "2")
                client.version shouldBe "2026-07-28"
                client.capabilities shouldBe objectOf("""{"roots":{}}""")
            }
        }

        test("gets every number as it is written") {
            val exact = objectOf("""{"price":1.50,"id":12345678901234567890.123456789}""")
            talking(service = { _, _ -> Outcome.Success(exact) }) {
                askStateless(METHOD)
                val stateless = answer().outcome.value()
                stateless["price"]?.toString() shouldBe "1.50"
                stateless["id"]?.toString() shouldBe "12345678901234567890.123456789"

                greet()
                ask(METHOD)
                answer().outcome.value() shouldBe exact
            }
        }

        test("may keep to itself who it is") {
            val seen = CompletableDeferred<ClientLine>()
            val service = Service { _, client ->
                seen.complete(client)
                Outcome.Success(nothing)
            }
            val version = """{"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28",""" +
                """"io.modelcontextprotocol/clientCapabilities":{}}}"""
            talking(service = service) {
                ask(method = "tools/list", params = objectOf(version))
                answer().outcome.value()
                seen.await().client shouldBe null
            }
        }

        test("learns what the server is") {
            talking(service = unknown) {
                askStateless(DISCOVER)
                val result = answer().outcome.value()
                result - "_meta" shouldBe objectOf(
                    """{"supportedVersions":["2026-07-28"],"capabilities":{"tools":{}},"instructions":"Be brief.",""" +
                        """"ttlMs":5000,"cacheScope":"public","resultType":"complete"}""",
                )
            }
        }

        test("learns what the server can do beyond the protocol") {
            val extensions = objectOf("""{"a/b":{}}""")
            val server = Party(name = "a", version = "1")
            talking(Introduction(server = server, capabilities = nothing, extensions = extensions), unknown) {
                askStateless(DISCOVER)
                val result = answer().outcome.value()
                result["capabilities"] shouldBe objectOf("""{"extensions":{"a/b":{}}}""")
            }
        }

        test("reaches the methods of tasks, which the SDK keeps to older versions") {
            val asked = mutableListOf<String>()
            val service = Service { request, _ ->
                asked += request.method
                Outcome.Success(nothing)
            }
            val methods = listOf("tasks/get", "tasks/update", "tasks/cancel")
            methods.forEach { method ->
                talking(service = service) {
                    askStateless(method)
                    val result = answer().outcome.value()
                    result.containsKey("resultType") shouldBe true
                }
            }
            asked shouldBe methods
        }

        test("learns no more than the server says") {
            talking(Introduction(server = Party(name = "a", version = "1"), capabilities = nothing), unknown) {
                askStateless(DISCOVER)
                val result = answer().outcome.value()
                result["instructions"] shouldBe null
                result["cacheScope"] shouldBe JsonPrimitive("private")
            }
        }
    }

    context("a request") {
        test("fails with the words of the service") {
            val failure = ProtocolFailure(OWN_CODE, "no", objectOf("""{"a":1}"""))
            talking(service = { _, _ -> Outcome.Failure(failure) }) {
                greet()
                ask(METHOD)
                answer().outcome.failure() shouldBe failure
            }
        }

        test("that breaks says nothing about why") {
            talking(service = { _, _ -> error(SECRET) }) {
                greet()
                ask(METHOD)
                val failure = answer().outcome.failure()
                failure.code shouldBe INTERNAL
                failure.message shouldNotContain SECRET
            }
        }

        test("goes on when the client is told something") {
            val service = Service { _, client ->
                client.notify("notifications/progress", objectOf("""{"progress":1}"""))
                Outcome.Success(nothing)
            }
            talking(service = service) {
                greet()
                ask(METHOD)
                val note = next()
                note.message shouldBe Message.Notification("notifications/progress", objectOf("""{"progress":1}"""))
                note.relatedTo shouldBe JsonPrimitive(1)
                next().relatedTo shouldBe JsonPrimitive(1)
            }
        }

        test("ends without an answer when the client cancels it") {
            val service = Hanging()
            talking(service = service) {
                greet()
                ask(METHOD)
                service.started.await()
                conversation.receive(Message.Notification("notifications/cancelled", objectOf("""{"requestId":1}""")))
                service.ended.await()
                ask(method = "ping", id = 2)
                answer().id shouldBe JsonPrimitive(2)
                isQuiet() shouldBe true
            }
        }

        test("ends with the conversation") {
            val service = Hanging()
            talking(service = service) {
                greet()
                ask(METHOD)
                service.started.await()
            }
            service.ended.await()
        }
    }

    context("a question") {
        val asking = Service { _, client -> client.ask(question, 10.seconds) }

        test("goes to the user and its answer comes back") {
            talking(service = asking) {
                greet()
                ask(METHOD)
                val asked = next()
                asked.relatedTo shouldBe JsonPrimitive(1)
                val request = asked.message as Message.Request
                request.method shouldBe ELICIT
                request.params["message"] shouldBe JsonPrimitive("Which?")
                val given = objectOf("""{"action":"accept","content":{"a":"b"}}""")
                conversation.receive(Message.Answer(request.id, Outcome.Success(given)))
                val result = answer().outcome.value()
                result["action"] shouldBe JsonPrimitive("accept")
                result["content"] shouldBe objectOf("""{"a":"b"}""")
            }
        }

        test("may fail at the client") {
            talking(service = asking) {
                greet()
                ask(METHOD)
                val request = next().message as Message.Request
                val refusal = ProtocolFailure(code = OWN_CODE, message = "no", data = JsonPrimitive(1))
                conversation.receive(Message.Answer(request.id, Outcome.Failure(refusal)))
                answer().outcome.failure().code shouldBe OWN_CODE
            }
        }

        test("has an end") {
            val brief = Service { _, client -> client.ask(question, 10.milliseconds) }
            talking(service = brief) {
                greet()
                ask(METHOD)
                next().message.shouldBeInstanceOf<Message.Request>()
                lastAnswer().outcome.failure().message shouldNotContain SECRET
            }
        }

        test("may go to the model of the client or be about its folders") {
            val table = mapOf(
                InputQuestion("sampling/createMessage", objectOf("""{"messages":[],"maxTokens":1}""")) to
                    """{"role":"assistant","content":{"type":"text","text":"a"},"model":"m"}""",
                InputQuestion("roots/list", nothing) to """{"roots":[{"uri":"file:///a"}]}""",
            )
            table.forEach { [question, given] ->
                talking(service = { _, client -> client.ask(question, 10.seconds) }) {
                    greet()
                    ask(METHOD)
                    val request = next().message as Message.Request
                    request.method shouldBe question.method
                    conversation.receive(Message.Answer(request.id, Outcome.Success(objectOf(given))))
                    answer().outcome.value() shouldBe objectOf(given)
                }
            }
        }

        test("that is none is not asked") {
            talking(
                service = { _, client ->
                    client.ask(
                        InputQuestion(ELICIT, objectOf("""{"mode":1}""")),
                        10.seconds,
                    )
                },
            ) {
                greet()
                ask(METHOD)
                answer().outcome.failure().code shouldBe INTERNAL
            }
        }
    }

    test("an answer to nothing is ignored") {
        talking(service = unknown) {
            greet()
            conversation.receive(Message.Answer(JsonPrimitive("other"), Outcome.Success(nothing)))
            conversation.receive(Message.Answer(JsonPrimitive("x"), Outcome.Success(nothing)))
            conversation.receive(Message.Answer(JsonNull, Outcome.Failure(ProtocolFailure(1, "no"))))
            ask("ping")
            answer().outcome.value() shouldBe nothing
        }
    }

    test("an introduction shows the server") {
        notes.toString() shouldBe """Introduction(Party("notes", "1.0"))"""
    }
})
