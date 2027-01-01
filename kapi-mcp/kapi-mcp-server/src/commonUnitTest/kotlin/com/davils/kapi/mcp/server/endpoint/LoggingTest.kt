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

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.call.LogEntry
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.server.LoggingSettingsBuilder
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.Session
import com.davils.kapi.mcp.server.fixture.Visitor
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.code
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.message
import com.davils.kapi.mcp.server.fixture.messagesOf
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.serverProfile
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val CALL: String = "tools/call"

private const val TELLING: String = """{"name":"l_tell"}"""

private const val SET: String = "logging/setLevel"

private const val METHOD_NOT_FOUND: Int = -32_601

private const val LOGGING: String = "logging"

private const val RESULT: String = "result"

private const val DEBUG: String = "debug"

private const val ERROR: String = "error"

private const val LOGGED: String = "notifications/message"

private val telling: Contribution = contribution("l") {
    tool("tell") {
        hints { isReadOnly = true }
        handle { call ->
            call.context.log(LogLevel.Debug, "detail")
            call.context.log(LogEntry(level = LogLevel.Info, data = JsonPrimitive("begun"), logger = "l"))
            call.context.log(LogLevel.Error, "broken")
            ToolResult.text("told")
        }
    }
}

private fun profileOf(block: LoggingSettingsBuilder.() -> Unit = {}): ServerProfile =
    serverProfile(name = "notes", version = "1") { logging(block) }

private fun List<JsonObject>.logged(): List<String> {
    val answer = last().member(RESULT)
    answer.getValue("content").toString() shouldContain "told"
    val notes = filter { message -> message.text("method") == LOGGED }
    return notes.map { note -> note.member("params").text("level") }
}

private suspend fun Visitor.told(level: String?): List<String> {
    val own = level?.let { name -> """{"io.modelcontextprotocol/logLevel":"$name"}""" } ?: "{}"
    return messagesOf(ask(stateless(method = CALL, params = TELLING, own = objectOf(own)))).logged()
}

private suspend fun Visitor.told(session: Session): List<String> =
    messagesOf(tell(message(method = CALL, params = TELLING), session.id)).logged()

private suspend fun abilitiesOf(profile: ServerProfile): JsonObject {
    val seen = mutableListOf<JsonObject>()
    serve(catalogOf(telling), profile = profile) { client ->
        seen += client.result(stateless("server/discover")).member("capabilities")
    }
    return seen.single()
}

class LoggingTest : FunSpec({
    test("a server says whether it tells") {
        abilitiesOf(profileOf())[LOGGING] shouldBe objectOf("{}")
        abilitiesOf(serverProfile(name = "notes", version = "1"))[LOGGING] shouldBe null
        abilitiesOf(profileOf { isEnabled = false })[LOGGING] shouldBe null
    }

    test("a request hears what it asked for on its own stream, and nothing unasked") {
        serve(catalogOf(telling), profile = profileOf { level = LogLevel.Debug }) { client ->
            client.told(level = DEBUG) shouldBe listOf(DEBUG, "info", ERROR)
            client.told(level = "info") shouldBe listOf("info", ERROR)
            client.told(level = "alert").shouldBeEmpty()
            client.told(level = null).shouldBeEmpty()
        }
    }

    test("an entry says where it is from") {
        val own = objectOf("""{"io.modelcontextprotocol/logLevel":"info"}""")
        serve(catalogOf(telling), profile = profileOf()) { client ->
            val heard = messagesOf(client.ask(stateless(method = CALL, params = TELLING, own = own)))
            heard.first().member("params") shouldBe objectOf("""{"level":"info","logger":"l","data":"begun"}""")
        }
    }

    test("a server that tells nothing says so") {
        serve(catalogOf(telling)) { client ->
            client.told(level = DEBUG).shouldBeEmpty()
            val session = Session.begin(client)
            session.ask(method = SET, params = """{"level":"debug"}""").code() shouldBe METHOD_NOT_FOUND
            client.told(session).shouldBeEmpty()
        }
    }

    test("a session hears from the level it set") {
        serve(catalogOf(telling), profile = profileOf()) { client ->
            val session = Session.begin(client)
            client.told(session).shouldBeEmpty()
            session.ask(method = SET, params = """{"level":"error"}""").member(RESULT) shouldBe objectOf("{}")
            client.told(session) shouldBe listOf(ERROR)
            session.ask(method = SET, params = """{"level":"loud"}""").code() shouldBe INVALID_PARAMS
            client.told(session) shouldBe listOf(ERROR)
            client.told(Session.begin(client)).shouldBeEmpty()
        }
    }

    test("a session starts at the level of the server") {
        serve(catalogOf(telling), profile = profileOf { level = LogLevel.Info }) { client ->
            client.told(Session.begin(client)) shouldBe listOf("info", ERROR)
        }
    }

    test("a request that tells too much is cut off") {
        serve(catalogOf(telling), profile = profileOf { maxEntries = 1 }) { client ->
            client.told(level = DEBUG) shouldBe listOf(DEBUG)
            client.told(level = DEBUG) shouldBe listOf(DEBUG)
        }
    }
})
