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

package com.davils.kapi.mcp.server.line

import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.ServerProfileBuilder
import com.davils.kapi.mcp.server.fixture.Board
import com.davils.kapi.mcp.server.fixture.COUNT
import com.davils.kapi.mcp.server.fixture.ECHO
import com.davils.kapi.mcp.server.fixture.HANDSHAKE
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.INVALID_REQUEST
import com.davils.kapi.mcp.server.fixture.TaskClient
import com.davils.kapi.mcp.server.fixture.WAIT
import com.davils.kapi.mcp.server.fixture.WHOAMI
import com.davils.kapi.mcp.server.fixture.Waiting
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.code
import com.davils.kapi.mcp.server.fixture.handshake
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.message
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.profile
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.fixture.toolsOf
import com.davils.kapi.mcp.server.serverProfile
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.io.Buffer
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val CALL: String = "tools/call"

private const val CANCELLED: String = "notifications/cancelled"

private const val PARSE: Int = -32_700

private const val METHOD_NOT_FOUND: Int = -32_601

private const val UNSUPPORTED: Int = -32_022

private const val LIST: String = "tools/list"

private const val RESULT: String = "result"

private const val PING: String = "ping"

private const val WAITING: String = """{"name":"$WAIT"}"""

private const val NO_UTF8: Int = 0xFF

private const val SMALL: Long = 200

private val nothing: JsonObject = JsonObject(emptyMap())

private fun profileOf(block: ServerProfileBuilder.() -> Unit): ServerProfile =
    serverProfile(name = "notes", version = "1", block = block)

private suspend fun written(content: ByteArray, server: LineServer): List<JsonObject> = Buffer().use { input ->
    input.write(content)
    Buffer().use { output ->
        server.serve(input, output)
        val lines = output.readString().lines()
        lines.filter(String::isNotEmpty).map(::objectOf)
    }
}

private suspend fun talk(
    vararg lines: String,
    waiting: Waiting = Waiting(),
    block: LineServerSettingsBuilder.() -> Unit = {},
): List<JsonObject> {
    val content = lines.joinToString("") { line -> line + "\n" }
    return written(content.encodeToByteArray(), lineServer(catalogOf(toolsOf(waiting)), profile, block))
}

private suspend fun answerTo(message: JsonObject): JsonObject = talk(message.toString()).single()

private suspend fun answerTo(content: ByteArray): JsonObject =
    written(content, lineServer(catalogOf(), profile) { maxLineBytes = SMALL }).single()

private fun List<JsonObject>.of(id: Int): JsonObject = single { message -> message["id"] == JsonPrimitive(id) }

private fun List<JsonObject>.resultOf(id: Int): JsonObject = of(id).member(RESULT)

private fun withId(message: JsonObject, id: Int): String = JsonObject(message + ("id" to JsonPrimitive(id))).toString()

class LineServerTest : FunSpec({
    context("lines") {
        test("are answered in the version without a handshake") {
            val answers = talk(
                stateless("server/discover").toString(),
                withId(stateless(method = CALL, params = """{"name":"$ECHO","arguments":{"text":"a\nb"}}"""), 2),
            )
            answers shouldHaveSize 2
            answers.resultOf(1).containsKey("supportedVersions") shouldBe true
            answers.of(2).toString() shouldContain "a\\nb"
        }

        test("are answered after a handshake") {
            val answers = talk(
                handshake.toString(),
                message("notifications/initialized", id = null).toString(),
                message(LIST, id = "2").toString(),
            )
            answers.resultOf(1).text("protocolVersion") shouldBe HANDSHAKE
            answers.resultOf(2).containsKey("tools") shouldBe true
        }

        test("without either are refused") {
            answerTo(message(LIST)).code() shouldBe INVALID_REQUEST
            answerTo(message(PING))[RESULT] shouldBe nothing
        }

        test("that hold no message are refused, blank ones skipped") {
            val answers = talk("{", "", " ", "[1]", stateless(PING).toString())
            answers.map { answer -> answer.code() } shouldBe listOf(PARSE, INVALID_REQUEST, METHOD_NOT_FOUND)
        }

        test("that say something wrong about themselves are refused") {
            val broken = message(method = PING, params = """{"_meta":{"progressToken":[]}}""")
            answerTo(broken).code() shouldBe INVALID_PARAMS
            val unknown = objectOf("""{"io.modelcontextprotocol/protocolVersion":"1999-01-01"}""")
            answerTo(stateless(LIST, own = unknown)).code() shouldBe UNSUPPORTED
        }

        test("that answer nothing or mean nothing are passed over") {
            val answers = talk(
                """{"jsonrpc":"2.0","id":7,"result":{}}""",
                message(CANCELLED, id = null).toString(),
                message(PING).toString(),
            )
            answers.resultOf(1).isEmpty() shouldBe true
        }

        test("that are too long are refused and the next one is read") {
            val long = "x".repeat(SMALL.toInt() * 100)
            val answers = talk(long, long, message(PING).toString(), long) { maxLineBytes = SMALL }
            answers.map { answer -> answer["error"] != null } shouldBe listOf(true, true, false, true)
        }

        test("may end without a line feed") {
            val content = message(PING).toString()
            answerTo(content.encodeToByteArray())[RESULT] shouldBe nothing
            answerTo(ByteArray(SMALL.toInt() + 1) { 'x'.code.toByte() }).code() shouldBe PARSE
        }

        test("that are no UTF-8 are refused") {
            answerTo(byteArrayOf(NO_UTF8.toByte(), '\n'.code.toByte())).code() shouldBe PARSE
        }

        test("carry what a call says on its way") {
            val own = objectOf("""{"progressToken":"p"}""")
            val answers = talk(stateless(method = CALL, params = """{"name":"$COUNT"}""", own = own).toString())
            answers.count { answer -> answer.text("method").endsWith("/progress") } shouldBe 2
            answers.last().containsKey(RESULT) shouldBe true
        }
    }

    test("an output that is gone ends no call and is tried once") {
        val pipe = BrokenPipe()
        Buffer().use { input ->
            repeat(times = 3) { input.writeString("${message(PING)}\n") }
            lineServer(catalogOf(), profile).serve(input, pipe.output)
        }
        pipe.tries shouldBe 1
    }

    context("a client that listens") {
        test("is told between the answers") {
            val board = Board()
            val listener = Listener("resources/updated") { board.told.complete(Unit) }
            val lines = listOf(
                handshake,
                message("notifications/initialized", id = null),
                message(method = "resources/subscribe", params = """{"uri":"note://b"}""", id = "2"),
                message(method = CALL, params = """{"name":"b_touch"}""", id = "3"),
            )
            Buffer().use { input ->
                lines.forEach { line -> input.writeString("$line\n") }
                lineServer(catalogOf(board.contribution), profile).serve(input, listener.output)
            }
            listener.lines.count { line -> "touched" in line } shouldBe 1
        }

        test("hears nothing where the server tells of no changes") {
            val silent = profileOf { subscriptions { isEnabled = false } }
            val listening = stateless(method = "subscriptions/listen", params = """{"notifications":{}}""")
            val answers = written("$listening\n".encodeToByteArray(), lineServer(catalogOf(), silent))
            answers.single().code() shouldBe METHOD_NOT_FOUND
        }

        test("does not keep the server from its end") {
            val listening = stateless(method = "subscriptions/listen", params = """{"notifications":{}}""")
            val answers = talk(listening.toString()) { drainTimeout = 10.seconds }
            answers shouldHaveSize 2
            answers.last().containsKey(RESULT) shouldBe true
        }
    }

    context("the end of the input") {
        test("lets a call finish") {
            val waiting = Waiting()
            waiting.released.complete(Unit)
            val answers = talk(stateless(method = CALL, params = WAITING).toString(), waiting = waiting)
            answers.of(1).toString() shouldContain "waited"
        }

        test("cancels one that takes too long") {
            val waiting = Waiting()
            val answers = talk(stateless(method = CALL, params = WAITING).toString(), waiting = waiting) {
                drainTimeout = 50.milliseconds
            }
            answers.shouldBeEmpty()
            waiting.cancelled.await()
        }
    }

    context("a call") {
        test("that is a task ends with the input") {
            val waiting = Waiting()
            val held = profileOf { tasks { after = Duration.ZERO } }
            val call = stateless(method = CALL, params = WAITING, own = TaskClient.holding)
            val server = lineServer(catalogOf(toolsOf(waiting)), held)
            val answers = written("$call\n".encodeToByteArray(), server)
            answers.single().toString() shouldContain "\"taskId\""
            waiting.cancelled.await()
        }

        test("that is no task yet ends when the client cancels it") {
            val waiting = Waiting()
            val held = profileOf { tasks { after = 1.minutes } }
            val call = stateless(method = CALL, params = WAITING, own = TaskClient.holding)
            val cancelling = message(method = CANCELLED, params = """{"requestId":1}""", id = null)
            val server = lineServer(catalogOf(toolsOf(waiting)), held)
            written("$call\n$cancelling\n".encodeToByteArray(), server).shouldBeEmpty()
        }

        test("ends when the client cancels it") {
            val waiting = Waiting()
            val answers = talk(
                stateless(method = CALL, params = WAITING).toString(),
                message(method = CANCELLED, params = """{"requestId":1}""", id = null).toString(),
                waiting = waiting,
            ) { drainTimeout = 10.seconds }
            answers.shouldBeEmpty()
        }

        test("runs once per id") {
            val call = stateless(method = CALL, params = WAITING).toString()
            val answers = talk(call, call) { drainTimeout = 50.milliseconds }
            answers.single().code() shouldBe INVALID_REQUEST
        }

        test("runs as whom the application vouches for") {
            val answers = talk(stateless(method = CALL, params = """{"name":"$WHOAMI"}""").toString()) {
                principal = principal("ada")
            }
            answers.of(1).toString() shouldContain "ada"
        }
    }
})
