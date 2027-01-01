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
import com.davils.kapi.mcp.client.fixture.OLDER
import com.davils.kapi.mcp.client.fixture.Program
import com.davils.kapi.mcp.client.fixture.discovered
import com.davils.kapi.mcp.client.fixture.heard
import com.davils.kapi.mcp.client.fixture.noteOf
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.LogEntry
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.core.reply.ToolResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.onSubscription
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val ABILITIES: String = """{"tools":{},"logging":{}}"""

private const val SET: String = "logging/setLevel"

private const val REFUSED: Int = -32_603

private val entries: List<String> = listOf(
    """{"level":"debug","data":"quiet"}""",
    """{"level":"loud","data":"none"}""",
    """{"level":"info"}""",
    """{"level":"info","logger":"db","data":{"rows":2}}""",
    """{"level":"error","data":"broken"}""",
)

private suspend fun Program.telling(asked: Asked): String? {
    if (asked.method == CALL) {
        entries.map { entry -> noteOf(name = "message", params = entry) }.forEach { note ->
            say(note.removePrefix("data: "))
        }
    }
    return asked.result(DONE).body.takeIf { asked.method == CALL }
}

private fun modern(): Program = Program { asked ->
    val found = asked.result(discovered(ABILITIES)).body.takeIf { asked.method == DISCOVER }
    found ?: telling(asked) ?: Program.answerOf(asked)
}

private fun older(abilities: String = ABILITIES, isWilling: Boolean = true): Program {
    val greeting = """{"protocolVersion":"$OLDER","capabilities":$abilities,"serverInfo":{"name":"a","version":"1"}}"""
    return Program { asked ->
        val set = asked.result("{}").takeIf { isWilling } ?: asked.refusal(REFUSED)
        val answers = mapOf(
            DISCOVER to asked.refusal(code = -32_601),
            INITIALIZE to asked.result(greeting),
            SET to set,
        )
        answers[asked.method]?.body ?: telling(asked) ?: Program.answerOf(asked)
    }
}

private fun Program.levels(): List<JsonElement?> {
    val metas = asked.filter { call -> call.method == CALL }.map { call -> call.params["_meta"] as? JsonObject }
    return metas.map { meta -> meta?.get("io.modelcontextprotocol/logLevel") }
}

private suspend fun Connection.hearing(block: suspend (ReceiveChannel<LogEntry>) -> Unit) {
    val ready = CompletableDeferred<Unit>()
    logs.onSubscription { ready.complete(Unit) }.heard { heard ->
        ready.await()
        block(heard)
    }
    close()
}

private suspend fun heardFrom(program: Program): List<LogEntry> {
    val heard = mutableListOf<LogEntry>()
    program.connected { logLevel = LogLevel.Info }.let { connection ->
        connection.hearing { entries ->
            connection.call(ECHO).value() shouldBe ToolResult.text("done")
            repeat(2) { heard += entries.receive() }
        }
    }
    return heard
}

private val expected: List<LogEntry> = listOf(
    LogEntry(level = LogLevel.Info, data = objectOf("""{"rows":2}"""), logger = "db"),
    LogEntry(LogLevel.Error, "broken"),
)

class LogTest : FunSpec({
    test("a server is told with every request what the application wants to hear, and heard") {
        val program = modern()
        heardFrom(program) shouldBe expected
        program.levels() shouldBe listOf(JsonPrimitive("info"))
        program.methods().count { method -> method == SET } shouldBe 0
    }

    test("an older server is told once, after the handshake") {
        val program = older()
        heardFrom(program) shouldBe expected
        val set = program.asked.single { asked -> asked.method == SET }
        set.params["level"] shouldBe JsonPrimitive("info")
        program.levels() shouldBe listOf(null)
    }

    test("an older server that does not want to know is used all the same") {
        val table = listOf(older(isWilling = false) to 1, older("""{"tools":{}}""") to 0)
        table.forEach { [program, times] ->
            heardFrom(program) shouldBe expected
            program.methods().count { method -> method == SET } shouldBe times
        }
    }

    test("a call that comes from another one says what it wants to hear as well") {
        val program = modern()
        val connection = program.connected { logLevel = LogLevel.Alert }
        connection.call(ECHO, context = CallContext.EMPTY.nested()).value() shouldBe ToolResult.text("done")
        connection.close()
        program.levels() shouldBe listOf(JsonPrimitive("alert"))
        val asked = program.asked.last { asked -> asked.method == CALL }
        asked.params.toString() shouldContain "com.davils.kapi/depth"
    }

    test("nothing is asked for and nothing is heard unless the application wants it") {
        listOf(modern(), older()).forEach { program ->
            val connection = program.connected()
            connection.hearing { entries ->
                connection.call(ECHO).value() shouldBe ToolResult.text("done")
                entries.tryReceive().isSuccess shouldBe false
            }
            program.levels() shouldBe listOf(null)
            program.methods().count { method -> method == SET } shouldBe 0
        }
    }

    test("an entry longer than allowed is left out") {
        val connection = modern().connected {
            logLevel = LogLevel.Info
            limits { maxLogLength = 80 }
        }
        connection.hearing { entries ->
            connection.call(ECHO).value() shouldBe ToolResult.text("done")
            entries.receive() shouldBe expected.last()
        }
    }
})
