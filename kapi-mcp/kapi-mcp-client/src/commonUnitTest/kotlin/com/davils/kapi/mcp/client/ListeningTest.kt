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

import com.davils.kapi.mcp.client.fixture.Herald
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.Program
import com.davils.kapi.mcp.client.fixture.eventsOf
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.heard
import com.davils.kapi.mcp.client.fixture.hurry
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.fixture.waitLong
import com.davils.kapi.mcp.client.listening.ServerChange
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.toList
import kotlin.time.Duration.Companion.milliseconds

private const val NOTE: String = "note://a"

private const val OTHER: String = "note://b"

private const val TOOLS: String = "tools/list_changed"

private const val UPDATED: String = "resources/updated"

private const val HEARING: String = "Listening"

private const val ROUNDS: Int = 3

private const val METHOD_NOT_FOUND: Int = -32_601

private const val INTERNAL: Int = -32_603

private const val EVERY_LIST: String =
    """"toolsListChanged":true,"promptsListChanged":true,"resourcesListChanged":true"""

private val toolsChanged: ServerChange = ServerChange.Definitions(DefinitionKind.Tool)

private val unsupported: ServerChange = ServerChange.Ended(RemoteFailure.Unsupported)

private fun refusing(number: Int, code: Int): Herald = Herald { asked ->
    when (listeners.size == number) {
        true -> refuse(asked, code)
        false -> agree(asked)
    }
}

private suspend fun toldBy(connection: Connection, resources: Set<String> = emptySet()): List<ServerChange> {
    val changes = connection.listen(resources = resources)
    return changes.toList()
}

private fun uriOf(uri: String): String = """{"uri":"$uri"}"""

class ListeningTest : FunSpec({
    test("who listens hears what the server says, and the next question asks it") {
        val herald = Herald()
        val connection = herald.connected()
        connection.listen(resources = setOf(NOTE)).heard { changes ->
            changes.receive() shouldBe ServerChange.Listening
            connection.tools().value()
            herald.tell(TOOLS)
            changes.receive() shouldBe toolsChanged
            connection.tools().value()
            herald.tell(name = UPDATED, params = uriOf(OTHER))
            herald.tell(name = UPDATED, params = uriOf("$NOTE/part"))
            changes.receive() shouldBe ServerChange.Contents("$NOTE/part")
            herald.tell("prompts/list_changed")
            changes.receive() shouldBe ServerChange.Definitions(DefinitionKind.Prompt)
        }
        herald.program.methods().count { method -> method == LIST } shouldBe 2
        val listener = herald.listeners.single()
        listener.params["notifications"] shouldBe objectOf("""{$EVERY_LIST,"resourceSubscriptions":["$NOTE"]}""")
        herald.awaitCancelled(listener)
    }

    test("everybody who listens shares a subscription, which grows without a gap") {
        val herald = Herald()
        val connection = herald.connected()
        connection.listen(kinds = setOf(DefinitionKind.Tool)).heard { tools ->
            tools.receive() shouldBe ServerChange.Listening
            connection.listen(kinds = setOf(DefinitionKind.Tool)).heard { others ->
                others.receive() shouldBe ServerChange.Listening
            }
            herald.listeners.size shouldBe 1
            connection.listen(kinds = emptySet(), resources = setOf(NOTE)).heard { notes ->
                notes.receive() shouldBe ServerChange.Listening
                herald.awaitCancelled(herald.listeners.first())
                herald.tell(TOOLS)
                herald.tell(name = UPDATED, params = uriOf(NOTE))
                tools.receive() shouldBe toolsChanged
                notes.receive() shouldBe ServerChange.Contents(NOTE)
            }
        }
        herald.listeners[1].params["notifications"] shouldBe
            objectOf("""{"toolsListChanged":true,"resourceSubscriptions":["$NOTE"]}""")
    }

    test("a subscription the server ends is made again, and everything counts as outdated") {
        val herald = Herald()
        val events = eventsOf(count = 4) { bus ->
            val connection = herald.connected { events = bus }
            connection.listen().heard { changes ->
                changes.receive() shouldBe ServerChange.Listening
                connection.tools().value()
                herald.finish(herald.listeners.last())
                val interrupted = changes.receive().shouldBeInstanceOf<ServerChange.Interrupted>()
                interrupted.failure.shouldBeInstanceOf<RemoteFailure.Unreachable>()
                changes.receive() shouldBe ServerChange.Listening
                connection.tools().value()
            }
        }
        herald.program.methods().count { method -> method == LIST } shouldBe 2
        events.drop(1).map { event -> event.substringBefore('(') } shouldBe
            listOf(HEARING, "ListeningFailed", HEARING)
    }

    test("a line that ends is opened again for who listens") {
        val herald = Herald()
        val connection = herald.connected()
        connection.listen().heard { changes ->
            changes.receive() shouldBe ServerChange.Listening
            herald.program.end()
            changes.receive().shouldBeInstanceOf<ServerChange.Interrupted>()
            changes.receive() shouldBe ServerChange.Listening
        }
        herald.program.opened shouldBe 2
    }

    test("a server that cannot be reached is tried again") {
        val herald = Herald()
        val broken = RemoteFailure.Unreachable("no line")
        val openings = mutableListOf<LineReceiver>()
        val line = object : ServerLine by herald.program {
            override suspend fun open(receiver: LineReceiver): RemoteFailure? {
                openings += receiver
                return broken.takeIf { openings.size == 1 } ?: herald.program.open(receiver)
            }
        }
        val connection = connection(line, "notes") {
            waitLong()
            listening { hurry() }
        }
        connection.listen().heard { changes ->
            changes.receive() shouldBe ServerChange.Interrupted(broken)
            changes.receive() shouldBe ServerChange.Listening
        }
    }

    test("nobody listens to a server that tells of nothing, or without need") {
        val silent = """{"tools":{},"resources":{"listChanged":false},"prompts":{}}"""
        val herald = Herald(capabilities = silent)
        toldBy(herald.connected(), setOf(NOTE)) shouldBe listOf(unsupported)
        herald.listeners shouldBe emptyList()

        val telling = Herald()
        toldBy(telling.connected { listening { isEnabled = false } }) shouldBe listOf(unsupported)
        val connection = telling.connected {
            listening {
                hurry()
                maxResources = 1
            }
        }
        connection.listen(kinds = setOf(DefinitionKind.Instructions)).toList() shouldBe listOf(unsupported)
        connection.listen(resources = setOf(NOTE, OTHER)).toList() shouldBe listOf(unsupported)
        telling.listeners shouldBe emptyList()
    }

    test("a resource the server does not tell of is not listened to, and the rest is") {
        val herald = Herald { asked -> agree(asked, objectOf("{$EVERY_LIST}")) }
        val connection = herald.connected()
        connection.listen().heard { changes ->
            changes.receive() shouldBe ServerChange.Listening
            connection.listen(emptySet(), setOf(NOTE)).toList() shouldBe listOf(unsupported)
            herald.tell(TOOLS)
            changes.receive() shouldBe toolsChanged
        }
    }

    test("a refusal ends the listening unless it may pass") {
        val deaf = Herald { asked -> refuse(asked, METHOD_NOT_FOUND) }
        val refused = RemoteFailure.Refused(METHOD_NOT_FOUND, "no")
        toldBy(deaf.connected()) shouldBe listOf(ServerChange.Ended(refused))

        val busy = refusing(number = 1, code = INTERNAL).connected()
        busy.listen().heard { changes ->
            changes.receive() shouldBe ServerChange.Interrupted(RemoteFailure.Refused(INTERNAL, "no"))
            changes.receive() shouldBe ServerChange.Listening
        }
    }

    test("a server that takes one listener at a time gets the next one after the first") {
        val herald = refusing(number = 2, code = METHOD_NOT_FOUND)
        val connection = herald.connected()
        connection.listen().heard { lists ->
            lists.receive() shouldBe ServerChange.Listening
            connection.listen(emptySet(), setOf(NOTE)).heard { notes ->
                notes.receive().shouldBeInstanceOf<ServerChange.Interrupted>()
                notes.receive() shouldBe ServerChange.Listening
            }
            lists.receive().shouldBeInstanceOf<ServerChange.Interrupted>()
            lists.receive() shouldBe ServerChange.Listening
        }
    }

    test("a server that does not confirm is not believed, whatever else it says") {
        val herald = Herald { asked ->
            when (listeners.size == 1) {
                true -> tell("subscriptions/acknowledged")
                false -> agree(asked)
            }
        }
        val connection = herald.connected { timeout = 50.milliseconds }
        connection.listen().heard { changes ->
            herald.program.say("""{"jsonrpc":"2.0","method":"notifications/subscriptions/acknowledged"}""")
            changes.receive() shouldBe ServerChange.Interrupted(RemoteFailure.TimedOut)
            changes.receive() shouldBe ServerChange.Listening
        }
    }

    test("a subscription does not last for ever, and nobody is told that it was renewed") {
        val herald = Herald()
        val connection = herald.connected {
            listening {
                hurry()
                maxAge = 30.milliseconds
            }
        }
        connection.listen().heard { changes ->
            List(ROUNDS) { changes.receive() } shouldBe List(ROUNDS) { ServerChange.Listening }
        }
    }

    test("a closed connection ends the listening") {
        val herald = Herald()
        val connection = herald.connected()
        connection.listen().heard { changes ->
            changes.receive() shouldBe ServerChange.Listening
            connection.close()
            changes.receive() shouldBe ServerChange.Ended(RemoteFailure.Closed)
            changes.receiveCatching().isClosed shouldBe true
        }
        connection.listen().toList() shouldBe listOf(ServerChange.Ended(RemoteFailure.Closed))
    }

    test("a connection that is closed while it opens is not open") {
        val asked = CompletableDeferred<Unit>()
        val program = Program {
            asked.complete(Unit)
            awaitCancellation()
        }
        val connection = program.connected { closeTimeout = 50.milliseconds }
        coroutineScope {
            val opening = async { connection.open() }
            val listening = async { connection.listen().toList() }
            asked.await()
            connection.close()
            opening.await().failure() shouldBe RemoteFailure.Closed
            listening.await() shouldBe listOf(ServerChange.Ended(RemoteFailure.Closed))
        }
    }

    test("who listens after everybody left hears the server again") {
        val herald = Herald()
        val connection = herald.connected()
        repeat(ROUNDS) { round ->
            connection.listen().heard { changes -> changes.receive() shouldBe ServerChange.Listening }
            herald.awaitCancelled(herald.listeners[round])
        }
        val ids = herald.listeners.map { asked -> asked.id }
        ids.toSet().size shouldBe ROUNDS
    }

    test("what a listener is told shows itself") {
        val shown = listOf(
            ServerChange.Listening to HEARING,
            toolsChanged to "Definitions(Tool)",
            ServerChange.Contents(NOTE) to "Contents(\"$NOTE\")",
            ServerChange.Interrupted(RemoteFailure.TimedOut) to "Interrupted(TimedOut)",
            unsupported to "Ended(Unsupported)",
        )
        shown.forEach { [change, text] -> change.toString() shouldBe text }
        val changes = shown.map { [change, _] -> change }
        changes.forEach { change -> changes.count { other -> change == other } shouldBe 1 }
        changes.toSet().size shouldBe shown.size
        (toolsChanged == ServerChange.Definitions(DefinitionKind.Prompt)) shouldBe false
        ServerChange.Contents(NOTE).hashCode() shouldBe ServerChange.Contents(NOTE).hashCode()
    }
})
