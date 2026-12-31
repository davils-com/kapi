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

package com.davils.kapi.mcp.protocol.client

import com.davils.kapi.mcp.protocol.client.fixture.ABILITIES
import com.davils.kapi.mcp.protocol.client.fixture.DISCOVERED
import com.davils.kapi.mcp.protocol.client.fixture.GREETED
import com.davils.kapi.mcp.protocol.client.fixture.LONGEST
import com.davils.kapi.mcp.protocol.client.fixture.Peer
import com.davils.kapi.mcp.protocol.client.fixture.failure
import com.davils.kapi.mcp.protocol.client.fixture.objectOf
import com.davils.kapi.mcp.protocol.client.fixture.value
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KLoggerFactory
import io.github.oshai.kotlinlogging.KotlinLoggingConfiguration
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.modelcontextprotocol.kotlin.sdk.shared.DEFAULT_REQUEST_TIMEOUT
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.milliseconds

private const val EXPIRED: Int = -32_001

private const val STATELESS: String = "2026-07-28"

private const val OLDER: String = "2025-06-18"

private const val META: String = "_meta"

private const val CHANGED: String = "notifications/tools/list_changed"

private const val METHOD: String = "tools/call"

private val nothing: JsonObject = objectOf("{}")

private fun unsupported(vararg versions: String): ProtocolFailure = ProtocolFailure(
    code = ErrorCodes.UNSUPPORTED_VERSION,
    message = "Not spoken",
    data = JsonObject(mapOf("supported" to JsonArray(versions.map(::JsonPrimitive)))),
)

class ConversationTest : FunSpec({
    test("the SDK writes no log") {
        val names = mutableListOf<String>()
        val before = KotlinLoggingConfiguration.loggerFactory
        KotlinLoggingConfiguration.loggerFactory = object : KLoggerFactory {
            override fun logger(name: String): KLogger {
                names += name
                return before.logger(name)
            }
        }
        val peer = Peer.older { request -> reply(request, "{}") }
        peer.conversation.open().value()

        names shouldBe emptyList()
    }

    context("opening") {
        test("asks a server of the version without a handshake once") {
            val peer = Peer.modern()

            val server = peer.conversation.open().value()

            server.version shouldBe STATELESS
            server.server shouldBe Party(name = "notes", version = "2")
            server.capabilities shouldBe objectOf("""{"tools":{}}""")
            server.instructions shouldBe "Be brief."
            peer.conversation.version shouldBe STATELESS
            peer.methods() shouldContainExactly listOf(MethodNames.DISCOVER)
            val meta = peer.last().params[META].shouldBeInstanceOf<JsonObject>()
            meta["io.modelcontextprotocol/protocolVersion"] shouldBe JsonPrimitive(STATELESS)
            meta["io.modelcontextprotocol/clientInfo"] shouldBe objectOf("""{"name":"probe","version":"1"}""")
        }

        test("says what the client can do, and to an older server something else") {
            val stateless = Peer.modern()
            stateless.conversation.open().value()
            val meta = stateless.last().params[META].shouldBeInstanceOf<JsonObject>()
            meta["io.modelcontextprotocol/clientCapabilities"] shouldBe objectOf(ABILITIES)

            val older = Peer.older()
            older.conversation.open().value()
            older.last().params["capabilities"] shouldBe objectOf("""{"elicitation":{"form":{}}}""")
        }

        test("asks for tasks and what a call needs, which the SDK does not know") {
            val answers = mapOf(
                "tasks/get" to """{"resultType":"complete","status":"working"}""",
                "tasks/cancel" to """{"resultType":"complete"}""",
                METHOD to """{"resultType":"input_required","requestState":"a"}""",
            )
            val peer = Peer.modern { request -> reply(request, answers.getValue(request.method)) }
            peer.conversation.open().value()
            answers.forEach { [method, answer] ->
                val said = peer.conversation.ask(method = method, params = nothing, timeout = LONGEST)
                said.value() shouldBe objectOf(answer)
            }
            peer.methods().drop(1) shouldBe answers.keys.toList()
        }

        test("takes a server that does not say who it is") {
            val nameless = DISCOVERED.substringBefore(""","_meta"""") + "}"
            val peer = Peer { message -> reply(message, nameless) }

            peer.conversation
                .open()
                .value()
                .server shouldBe null
        }

        test("shakes hands with an older server") {
            val peer = Peer.older()

            val server = peer.conversation.open().value()

            server.version shouldBe OLDER
            server.server shouldBe Party(name = "notes", version = "1", title = "Notes")
            server.instructions shouldBe "Be kind."
            peer.methods() shouldContainExactly
                listOf(MethodNames.DISCOVER, MethodNames.INITIALIZE, MethodNames.INITIALIZED)
        }

        test("takes the time limit of the SDK for one") {
            val expired = ProtocolFailure(EXPIRED, "Late", objectOf("""{"timeout":60000}"""))
            val table = listOf(
                expired to AskFailure.TimedOut,
                ProtocolFailure(expired.code, "Late", JsonPrimitive(1)).let { failure ->
                    failure to AskFailure.Refused(failure)
                },
            )
            table.forEach { [failure, expected] ->
                val peer = Peer.modern { request -> refuse(request, failure) }
                peer.conversation.open().value()
                peer.conversation.ask(METHOD, nothing, LONGEST).failure() shouldBe expected
            }
            ClientProfile.MAX_OPENING shouldBe DEFAULT_REQUEST_TIMEOUT
        }

        test("falls back only where the refusal leaves room for it") {
            val table = listOf(
                unsupported(OLDER) to true,
                unsupported("2027-01-01") to false,
                ProtocolFailure(ErrorCodes.UNSUPPORTED_VERSION, "Not spoken") to false,
                ProtocolFailure(ErrorCodes.HEADER_MISMATCH, "Header") to false,
                ProtocolFailure(ErrorCodes.MISSING_CAPABILITY, "Capability") to false,
                ProtocolFailure(ErrorCodes.METHOD_NOT_FOUND, "Unknown") to true,
            )
            table.forEach { [failure, isTried] ->
                val peer = Peer { message ->
                    val isGreeting = (message as? Message.Request)?.method == MethodNames.INITIALIZE
                    val isQuestion = message is Message.Request
                    if (isGreeting) reply(message, GREETED)
                    if (isQuestion && !isGreeting) refuse(message, failure)
                    null
                }

                val opened = peer.conversation.open()

                (MethodNames.INITIALIZE in peer.methods()) shouldBe isTried
                if (!isTried) opened.failure() shouldBe AskFailure.Refused(failure)
            }
        }

        test("leaves it to the outlet what silence and a lost message mean") {
            listOf(true, false).forEach { isLikely ->
                val lost = Peer(hints = { failure -> isLikely && failure == "lost" }) { "lost" }
                lost.conversation.open().failure() shouldBe AskFailure.Undelivered("lost")
                (MethodNames.INITIALIZE in lost.methods()) shouldBe isLikely

                val silent = Peer(timeout = 50.milliseconds, hints = { failure -> isLikely && failure == null })
                silent.conversation.open().failure() shouldBe AskFailure.TimedOut
                (MethodNames.INITIALIZE in silent.methods()) shouldBe isLikely
            }
        }

        test("tries a handshake after an answer without a version, but not after its end") {
            val nameless = Peer { message ->
                val isGreeting = (message as? Message.Request)?.method == MethodNames.INITIALIZE
                if (message is Message.Request) reply(message, GREETED.takeIf { isGreeting } ?: "{}")
                null
            }
            nameless.conversation
                .open()
                .value()
                .version shouldBe OLDER

            val ended = Peer { null.also { conversation.close() } }
            ended.conversation.open().failure() shouldBe AskFailure.Closed
            ended.methods() shouldContainExactly listOf(MethodNames.DISCOVER)
        }

        test("speaks only what it is told to") {
            val stateless = Peer(mode = NegotiationMode.Stateless) { message ->
                refuse(message, unsupported(OLDER))
            }
            stateless.conversation.open().failure() shouldBe AskFailure.Refused(unsupported(OLDER))
            stateless.methods() shouldContainExactly listOf(MethodNames.DISCOVER)

            val handshake = Peer(mode = NegotiationMode.Handshake) { message ->
                if (message is Message.Request) reply(message, GREETED)
                null
            }
            handshake.conversation
                .open()
                .value()
                .version shouldBe OLDER
            handshake.methods() shouldContainExactly listOf(MethodNames.INITIALIZE, MethodNames.INITIALIZED)
        }

        test("does not take an answer that is none") {
            val nonsense = Peer(mode = NegotiationMode.Handshake) { message -> reply(message, """{"tools":[]}""") }
            nonsense.conversation.open().failure() shouldBe AskFailure.Unusable

            val future = Peer(mode = NegotiationMode.Handshake) { message ->
                reply(message, GREETED.replace(oldValue = OLDER, newValue = "2031-01-01"))
            }
            future.conversation.open().failure() shouldBe AskFailure.Unusable

            val other = Peer(mode = NegotiationMode.Stateless) { message ->
                reply(message, DISCOVERED.replace(oldValue = STATELESS, newValue = "2031-01-01"))
            }
            val unknown = other.conversation.open().failure()
            unknown.shouldBeInstanceOf<AskFailure.Refused>().failure.code shouldBe ErrorCodes.UNSUPPORTED_VERSION
        }

        test("does not wait forever for the last step of a handshake") {
            val peer = Peer(mode = NegotiationMode.Handshake) { message ->
                if (message is Message.Request) reply(message, GREETED)
                "lost".takeIf { message is Message.Notification }
            }

            peer.conversation.open().failure() shouldBe AskFailure.Undelivered("lost")
        }
    }

    context("asking") {
        test("passes parameters and results as they are") {
            val params = """{"name":"add","arguments":{"a":1.50,"b":null},"_meta":{"com.example/own":1}}"""
            val result = """{"content":[{"type":"new"}],"unknown":{"deep":[2.0,12345678901234567890.123456789]}}"""
            val peer = Peer.modern { request -> reply(request, result) }
            peer.conversation.open().value()

            val answer = peer.conversation.ask(METHOD, objectOf(params), LONGEST).value()

            answer shouldBe objectOf(result)
            val sent = peer.last()
            sent.method shouldBe METHOD
            sent.params["arguments"] shouldBe objectOf("""{"a":1.50,"b":null}""")
            val meta = sent.params[META].shouldBeInstanceOf<JsonObject>()
            meta.keys shouldBe setOf(
                "com.example/own",
                "io.modelcontextprotocol/protocolVersion",
                "io.modelcontextprotocol/clientCapabilities",
                "io.modelcontextprotocol/clientInfo",
            )
        }

        test("passes a result of any type") {
            val waiting = objectOf("""{"resultType":"input_required","inputRequests":{"a":{}},"requestState":"s"}""")
            val peer = Peer.modern { request -> reply(request, waiting.toString()) }
            peer.conversation.open().value()

            peer.conversation.ask(METHOD, nothing, LONGEST).value() shouldBe waiting
        }

        test("adds nothing for an older server") {
            val peer = Peer.older { request -> reply(request, "{}") }
            peer.conversation.open().value()

            peer.conversation.ask(METHOD, objectOf("""{"name":"add"}"""), LONGEST).value() shouldBe nothing

            peer.last().params shouldBe objectOf("""{"name":"add"}""")
        }

        test("tells why there is no result") {
            val failure = ProtocolFailure(ErrorCodes.INVALID_PARAMS, "Unknown tool", JsonPrimitive("add"))
            val refusing = Peer.modern { request -> refuse(request, failure) }
            refusing.conversation.open().value()
            refusing.conversation.ask(METHOD, nothing, LONGEST).failure() shouldBe AskFailure.Refused(failure)

            val losing = Peer.modern { "lost" }
            losing.conversation.open().value()
            losing.conversation.ask(METHOD, nothing, LONGEST).failure() shouldBe AskFailure.Undelivered("lost")
        }

        test("gives up after the time and tells the server") {
            val peer = Peer.modern { awaitCancellation() }
            peer.conversation.open().value()

            peer.conversation.ask(METHOD, nothing, 50.milliseconds).failure() shouldBe AskFailure.TimedOut

            peer.methods() shouldContainExactly listOf(MethodNames.DISCOVER, METHOD, MethodNames.CANCELLED)
        }

        test("reports the progress in order") {
            val peer = Peer.modern { request ->
                val token = request.params[META].shouldBeInstanceOf<JsonObject>()["progressToken"]
                val half = """"progress":1,"total":2,"message":"half""""
                listOf(half, """"progress":2""").forEach { report ->
                    say(method = MethodNames.PROGRESS, params = """{"progressToken":${token ?: "none"},$report}""")
                }
                reply(request, "{}")
            }
            peer.conversation.open().value()
            val reports = mutableListOf<List<Any?>>()

            val answer = peer.conversation.ask(METHOD, nothing, LONGEST) { done, total, message ->
                reports += listOf(done, total, message)
                error("does not hurt the call")
            }

            answer.value() shouldBe nothing
            reports shouldContainExactly listOf(listOf(1.0, 2.0, "half"), listOf(2.0, null, null))
        }
    }

    context("closing") {
        test("ends open questions") {
            val asked = CompletableDeferred<Unit>()
            val peer = Peer.modern {
                null.also { asked.complete(Unit) shouldBe true }
            }
            peer.conversation.open().value()

            coroutineScope {
                val answer = async { peer.conversation.ask(METHOD, nothing, LONGEST) }
                asked.await()
                peer.conversation.close()
                answer.await().failure() shouldBe AskFailure.Closed
            }
            peer.conversation.version shouldBe null
        }

        test("ends a question that is still on its way") {
            val asked = CompletableDeferred<Unit>()
            val peer = Peer.modern {
                asked.complete(Unit) shouldBe true
                awaitCancellation()
            }
            peer.conversation.open().value()

            coroutineScope {
                val answer = async { peer.conversation.ask(METHOD, nothing, LONGEST) }
                asked.await()
                peer.conversation.close()
                answer.await().failure() shouldBe AskFailure.Closed
            }
        }

        test("leaves nothing to ask or receive") {
            val peer = Peer()

            peer.conversation.ask(METHOD, nothing, LONGEST).failure() shouldBe AskFailure.Closed
            peer.say(method = CHANGED, params = "{}")
            peer.conversation.close()

            peer.sent shouldBe emptyList()
            peer.heard shouldBe emptyList()
        }
    }

    context("the desk") {
        test("answers what an older server asks") {
            val peer = Peer.older()
            peer.conversation.open().value()

            listOf("roots/list", "broken", "sampling/createMessage").forEachIndexed { id, method ->
                peer.conversation.receive(Message.Request(JsonPrimitive(id), method, nothing))
            }

            peer.answered(0).value() shouldBe objectOf("""{"roots":[]}""")
            peer.answered(1).failure() shouldBe ProtocolFailure.INTERNAL
            peer.answered(2).failure().code shouldBe Peer.CODE
        }

        test("hears what a server reports") {
            val peer = Peer.modern()
            peer.conversation.open().value()

            peer.say(method = CHANGED, params = """{"_meta":{"a":1}}""")

            val heard = peer.heard.single()
            heard.method shouldBe CHANGED
            heard.params shouldBe objectOf("""{"_meta":{"a":1}}""")
        }
    }
})
