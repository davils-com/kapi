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

import com.davils.kapi.mcp.client.fixture.DISCOVER
import com.davils.kapi.mcp.client.fixture.GREETED
import com.davils.kapi.mcp.client.fixture.Herald
import com.davils.kapi.mcp.client.fixture.INITIALIZE
import com.davils.kapi.mcp.client.fixture.OLDER
import com.davils.kapi.mcp.client.fixture.Program
import com.davils.kapi.mcp.client.fixture.SESSION
import com.davils.kapi.mcp.client.fixture.SESSION_FIELD
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.TELLING
import com.davils.kapi.mcp.client.fixture.heard
import com.davils.kapi.mcp.client.fixture.hurry
import com.davils.kapi.mcp.client.fixture.noteOf
import com.davils.kapi.mcp.client.fixture.textIn
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.listening.ServerChange
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.toList
import kotlin.time.Duration.Companion.milliseconds

private const val NOTE: String = "note://a"

private const val HIDDEN: String = "note://hidden"

private const val BUSY: String = "note://busy"

private const val SUBSCRIBE: String = "resources/subscribe"

private const val UNSUBSCRIBE: String = "resources/unsubscribe"

private const val TOOLS: String = "tools/list_changed"

private const val GREETING: String =
    """{"protocolVersion":"$OLDER","capabilities":$TELLING,"serverInfo":{"name":"notes","version":"1"}}"""

private const val EMPTY: String = "{}"

private const val INVALID_PARAMS: Int = -32_602

private const val INTERNAL: Int = -32_603

private fun older(): Program {
    var isBusy = true
    return Program { asked ->
        val uri = textIn(asked.params, "uri")
        val refused = mapOf(HIDDEN to INVALID_PARAMS, BUSY to INTERNAL.takeIf { isBusy })
        isBusy = isBusy && uri != BUSY
        val answers = mapOf(
            DISCOVER to asked.refusal(code = -32_601),
            INITIALIZE to asked.result(GREETING),
            SUBSCRIBE to (refused[uri]?.let { code -> asked.refusal(code) } ?: asked.result(EMPTY)),
            UNSUBSCRIBE to asked.result(EMPTY),
        )
        answers[asked.method]?.body ?: Program.answerOf(asked)
    }
}

private fun Program.urisOf(method: String): List<String?> =
    asked.filter { call -> call.method == method }.map { call -> textIn(call.params, "uri") }

private suspend fun Program.tell(name: String, params: String = EMPTY) {
    say(noteOf(name, params).removePrefix("data: "))
}

private fun siteOf(vararg streams: Served): Site = Site.older {
    on(INITIALIZE) { asked -> asked.result(GREETING).copy(headers = mapOf(SESSION_FIELD to SESSION)) }
    on("GET") { streams[(count("GET") - 1).coerceAtMost(streams.lastIndex)] }
}

class OlderListeningTest : FunSpec({
    test("an older server is asked for each resource and tells of its lists by itself") {
        val program = older()
        val connection = program.connected { listening { hurry() } }
        connection.listen().heard { lists ->
            lists.receive() shouldBe ServerChange.Listening
            connection.listen(emptySet(), setOf(NOTE)).heard { notes ->
                notes.receive() shouldBe ServerChange.Listening
                program.tell(name = "resources/updated", params = """{"uri":"$NOTE"}""")
                notes.receive() shouldBe ServerChange.Contents(NOTE)
            }
            connection.listen(emptySet(), setOf("note://b")).heard { notes ->
                notes.receive() shouldBe ServerChange.Listening
            }
            program.tell(TOOLS)
            lists.receive() shouldBe ServerChange.Definitions(DefinitionKind.Tool)
        }
        program.urisOf(SUBSCRIBE) shouldBe listOf(NOTE, "note://b")
        program.urisOf(UNSUBSCRIBE) shouldContain NOTE
        connection.close()
    }

    test("a resource an older server refuses is not listened to, and one it cannot take now is asked for again") {
        val program = older()
        val connection = program.connected { listening { hurry() } }
        connection.listen(emptySet(), setOf(HIDDEN)).toList() shouldBe
            listOf(ServerChange.Ended(RemoteFailure.Unsupported))
        connection.listen(emptySet(), setOf(BUSY)).heard { notes ->
            notes.receive().shouldBeInstanceOf<ServerChange.Interrupted>()
            notes.receive() shouldBe ServerChange.Listening
        }
        connection.close()
    }

    test("the line of an older server that ends is opened again") {
        val program = older()
        val connection = program.connected { listening { hurry() } }
        connection.listen().heard { lists ->
            lists.receive() shouldBe ServerChange.Listening
            program.end()
            lists.receive().shouldBeInstanceOf<ServerChange.Interrupted>()
            lists.receive() shouldBe ServerChange.Listening
        }
        program.opened shouldBe 2
        connection.close()
    }

    test("the listening to an older server is renewed after a while") {
        val connection = older().connected {
            listening {
                hurry()
                maxAge = 30.milliseconds
            }
        }
        connection.listen(resources = setOf(NOTE)).heard { changes ->
            changes.receive() shouldBe ServerChange.Listening
            changes.receive() shouldBe ServerChange.Listening
        }
        connection.close()
    }

    test("the stream of an older server over HTTP is heard, and opened again") {
        val events = Channel<String>()
        val site = siteOf(Served.live(events), Served.live(Channel()))
        site.connected({ listening { hurry() } }) { connection ->
            connection.listen().heard { changes ->
                changes.receive() shouldBe ServerChange.Listening
                events.send(noteOf(TOOLS))
                changes.receive() shouldBe ServerChange.Definitions(DefinitionKind.Tool)
                events.close()
                changes.receive().shouldBeInstanceOf<ServerChange.Interrupted>()
                changes.receive() shouldBe ServerChange.Listening
            }
        }
        val stream = site.last("GET")
        listOf(stream.header(SESSION_FIELD), stream.header("Accept")?.contains("text/event-stream")) shouldBe
            listOf(SESSION, true)
    }

    test("an older server without such a stream tells of nothing") {
        val table = listOf(
            Served(status = 405, body = "") to RemoteFailure.Unsupported,
            Served(status = 403, body = "") to RemoteFailure.Forbidden(),
            Served.stream("""data: {"jsonrpc":"2.0","id":null,"error":{"code":-1,"message":"no"}}""") to
                RemoteFailure.Unsupported,
            Served(body = EMPTY) to RemoteFailure.Malformed("The answer is no message that answers the question"),
        )
        table.forEach { [served, failure] ->
            siteOf(served).connected { connection ->
                val changes = connection.listen().toList()
                changes.last() shouldBe ServerChange.Ended(failure)
            }
        }
        siteOf(Served(status = 503, body = ""), Served.live(Channel())).connected({
            listening { hurry() }
        }) { connection ->
            connection.listen().heard { changes ->
                changes.receive() shouldBe ServerChange.Interrupted(RemoteFailure.Rejected(status = 503))
                changes.receive() shouldBe ServerChange.Listening
            }
        }
    }

    test("a session the server forgot is opened again for who listens") {
        val site = siteOf(Served(status = 404, body = ""), Served.live(Channel()))
        site.connected({ listening { hurry() } }) { connection ->
            connection.open().value()
            connection.listen().heard { changes ->
                changes.receive().shouldBeInstanceOf<ServerChange.Interrupted>()
                changes.receive() shouldBe ServerChange.Listening
            }
        }
        site.count(INITIALIZE) shouldBe 2
    }

    test("an older server that declares nothing is not listened to") {
        val connections = listOf(
            Herald(capabilities = EMPTY).connected { mode = ConnectionMode.Stateless },
            Program.older { GREETED }.connected(),
        )
        connections.forEach { connection ->
            connection.listen().toList() shouldBe listOf(ServerChange.Ended(RemoteFailure.Unsupported))
        }
    }
})
