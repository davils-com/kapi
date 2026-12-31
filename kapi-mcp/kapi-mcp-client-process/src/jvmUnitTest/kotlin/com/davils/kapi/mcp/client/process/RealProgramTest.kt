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

package com.davils.kapi.mcp.client.process

import com.davils.kapi.mcp.client.Connection
import com.davils.kapi.mcp.client.ConnectionMode
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.SecretSource
import com.davils.kapi.mcp.client.process.fixture.NAME
import com.davils.kapi.mcp.client.process.fixture.NOTE_VARIABLE
import com.davils.kapi.mcp.client.process.fixture.scoped
import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.remoteServer
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.runtime.core.security.Secret
import com.davils.knot.process.processLauncher
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.io.path.exists
import kotlin.time.Duration.Companion.minutes

private const val MAIN: String = "com.davils.kapi.mcp.client.process.fixture.NotesProgramKt"

private const val SAY: String = "p_say"

private val nothing: JsonObject = JsonObject(emptyMap())

private fun java(): String {
    val home = Path.of(System.getProperty("java.home"), "bin")
    val program = home.resolve("java.exe").takeIf(Path::exists) ?: home.resolve("java")
    val real = program.toRealPath()
    return real.toString()
}

private fun alive(): Long {
    val self = ProcessHandle.current()
    val programs = self.children().map { child -> child.info().command() }
    return programs.filter { program -> program.orElse("") == java() }.count()
}

private suspend fun Connection.say(text: String): String {
    val answer = call(SAY, JsonObject(mapOf("text" to JsonPrimitive(text))))
    val success = answer.shouldBeInstanceOf<Outcome.Success<ToolReply>>()
    val result = success.value.shouldBeInstanceOf<ToolResult>()
    val content = result.content.single()
    return content.shouldBeInstanceOf<Content.Text>().text
}

private suspend fun connected(
    log: ProgramLog,
    connectionMode: ConnectionMode,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    block: suspend (Connection) -> Unit,
) {
    val server = remoteServer(NAME) {
        endpoint = RemoteEndpoint.Process(
            executable = java(),
            arguments = listOf(MAIN),
            variables = mapOf("CLASSPATH" to System.getProperty("java.class.path")),
            secretVariables = mapOf(NOTE_VARIABLE to "note"),
        )
    }
    val watched: ProcessLineSettingsBuilder.() -> Unit = {
        this.log = log
        exitGrace = 1.minutes
        secrets = SecretSource { Secret("!") }
    }
    scoped(dispatcher) { scope ->
        val launcher = processLauncher(scope, dispatcher) { name = "mcp" }
        val connection = connection(launcher = launcher, scope = scope, server = server, line = watched) {
            mode = connectionMode
            timeout = 1.minutes
            openTimeout = 1.minutes
            probeTimeout = 1.minutes
        }
        block(connection)
        connection.close()
        alive() shouldBe 0
    }
}

class RealProgramTest : FunSpec({
    test("a program is started, asked, started again after a fall, and ended") {
        listOf(ConnectionMode.Automatic, ConnectionMode.Handshake).forEach { mode ->
            val lines = ConcurrentLinkedQueue<String>()
            connected(log = { entry -> lines += entry.text }, connectionMode = mode) { connection ->
                connection.say("Köln") shouldBe "Köln!"
                alive() shouldBe 1

                val fallen = connection.call("p_fall", nothing)
                fallen.shouldBeInstanceOf<Outcome.Failure<*>>().failure.shouldBeInstanceOf<RemoteFailure.Unreachable>()

                connection.say("again") shouldBe "again!"
            }
            lines.toList() shouldBe listOf("ready", "bye", "ready", "bye")
        }
    }
})
