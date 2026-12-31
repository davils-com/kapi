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
import com.davils.kapi.mcp.client.fixture.CANCELLED
import com.davils.kapi.mcp.client.fixture.DISCOVER
import com.davils.kapi.mcp.client.fixture.DONE
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.GREETED
import com.davils.kapi.mcp.client.fixture.INITIALIZE
import com.davils.kapi.mcp.client.fixture.INITIALIZED
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.OLDER
import com.davils.kapi.mcp.client.fixture.Program
import com.davils.kapi.mcp.client.fixture.STATELESS
import com.davils.kapi.mcp.client.fixture.Silent
import com.davils.kapi.mcp.client.fixture.eventsOf
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.toolNames
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.core.reply.ToolResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val CHANGED: String = """{"jsonrpc":"2.0","method":"notifications/tools/list_changed"}"""

private const val LONG: Int = 4_096

private suspend fun openingOf(line: ServerLine): RemoteFailure {
    val connection = connection(line, "a")
    return connection.open().failure()
}

class LineTest : FunSpec({
    test("a server that takes no messages any more keeps nobody waiting longer than the timeouts") {
        val program = Program { asked ->
            if (asked.method in setOf(CALL, CANCELLED)) awaitCancellation()
            Program.answerOf(asked)
        }
        val connection = program.connected {
            callTimeout = 50.milliseconds
            closeTimeout = 50.milliseconds
        }
        withTimeout(10.seconds) { connection.call(ECHO).failure() shouldBe RemoteFailure.TimedOut }
        program.methods() shouldContain CANCELLED
        connection.close()
    }

    test("a server is reached over a line of the application") {
        val program = Program { asked -> Program.answerOf(asked) }
        val connection = program.connected()
        connection.open().value().protocolVersion shouldBe STATELESS
        connection.call(ECHO).value() shouldBe ToolResult.text("done")
        connection.close()
        program.methods() shouldBe listOf(DISCOVER, LIST, CALL)
        listOf(program.opened, program.closed) shouldBe listOf(1, 1)
    }

    test("an older program gets its handshake over the same line") {
        val program = Program { asked ->
            val refused = asked.refusal(code = -32_601).body.takeIf { asked.method == DISCOVER }
            val greeted = asked.result(GREETED).body.takeIf { asked.method == INITIALIZE }
            refused ?: greeted ?: Program.answerOf(asked)
        }
        val connection = program.connected()
        connection.open().value().protocolVersion shouldBe OLDER
        program.methods() shouldBe listOf(DISCOVER, INITIALIZE, INITIALIZED)
        program.opened shouldBe 1
    }

    test("a program that ended is started again by the next question") {
        val program = Program { asked -> Program.answerOf(asked) }
        val events = eventsOf(count = 4) { bus ->
            val connection = program.connected { events = bus }
            connection.toolNames() shouldBe listOf(ECHO)
            program.end()
            connection.call(ECHO).value()
            connection.close()
        }
        events shouldBe listOf(
            "Opened(notes, $STATELESS)",
            "Lost(notes)",
            "Opened(notes, $STATELESS)",
            "Closed(notes)",
        )
        program.opened shouldBe 2
    }

    test("a call that was running when the program ended is not made twice") {
        val program = Program { asked ->
            if (asked.method == CALL) end()
            Program.answerOf(asked).takeIf { asked.method != CALL }
        }
        val connection = program.connected()
        connection.call(ECHO).failure()::class shouldBe RemoteFailure.Unreachable::class
        program.methods().count { method -> method == CALL } shouldBe 1
    }

    test("a program may speak without being asked") {
        val program = Program { asked -> Program.answerOf(asked) }
        val connection = program.connected()
        connection.toolNames()
        val kinds = coroutineScope {
            val change = async(start = CoroutineStart.UNDISPATCHED) {
                connection.changes.first()
            }
            program.say("nonsense")
            program.say(CHANGED)
            change.await()
        }
        kinds shouldBe DefinitionKind.Tool
        connection.toolNames()
        program.methods().count { method -> method == LIST } shouldBe 2
    }

    test("a message that is too large is not read, whether in characters or in bytes") {
        listOf("x".repeat(LONG), "ü".repeat(LONG / 2)).forEach { text ->
            val program = Program { asked ->
                val large = asked.result(DONE.replace(oldValue = "done", newValue = text)).body
                large.takeIf { asked.method == CALL } ?: Program.answerOf(asked)
            }
            val connection = program.connected {
                callTimeout = 50.milliseconds
                limits { maxMessageBytes = LONG }
            }
            connection.call(ECHO).failure() shouldBe RemoteFailure.TimedOut
        }
    }

    test("a line that cannot be opened or written to is a failure") {
        val missing = object : ServerLine {
            override suspend fun open(receiver: LineReceiver): RemoteFailure = RemoteFailure.SecretMissing("key")

            override suspend fun send(message: String): RemoteFailure? = null

            override suspend fun close(): Unit = Unit
        }
        openingOf(missing) shouldBe RemoteFailure.SecretMissing("key")
        val broken = Silent { error("a detail nobody may see") }
        openingOf(broken) shouldBe RemoteFailure.Unreachable("The line to the server failed")
        val refusing = Silent { RemoteFailure.Forbidden() }
        openingOf(refusing) shouldBe RemoteFailure.Forbidden()
    }

    test("a program that says nothing is asked for a handshake and then given up") {
        val silent = Silent { null }
        val connection = connection(silent, "a") {
            probeTimeout = 20.milliseconds
            openTimeout = 20.milliseconds
        }
        connection.open().failure() shouldBe RemoteFailure.TimedOut
        silent.methods.distinct() shouldBe listOf(DISCOVER, "notifications/cancelled", INITIALIZE)
    }

    test("the answers of a program say which question they belong to") {
        val seen = mutableListOf<Asked>()
        val program = Program { asked ->
            seen += asked
            Program.answerOf(asked)
        }
        val connection = program.connected()
        connection.call(ECHO).value()
        seen.map(Asked::id).toSet().size shouldBe seen.size
    }
})
