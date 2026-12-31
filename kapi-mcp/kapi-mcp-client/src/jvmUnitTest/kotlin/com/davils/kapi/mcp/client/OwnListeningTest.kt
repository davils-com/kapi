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

import com.davils.kapi.mcp.client.fixture.Newsroom
import com.davils.kapi.mcp.client.fixture.PAPER
import com.davils.kapi.mcp.client.fixture.WAIT
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.heard
import com.davils.kapi.mcp.client.fixture.hurry
import com.davils.kapi.mcp.client.fixture.piped
import com.davils.kapi.mcp.client.fixture.profile
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.fixture.visited
import com.davils.kapi.mcp.client.listening.ServerChange
import com.davils.kapi.mcp.client.pin.PinTrust
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.operation.schema.jsonSchemas
import com.davils.kapi.mcp.server.line.lineServer
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.seconds

private const val FAR: String = "far"

private const val WRITE: String = "write"

private val modes: List<ConnectionMode> = listOf(ConnectionMode.Automatic, ConnectionMode.Handshake)

private fun ConnectionSettingsBuilder.listenIn(mode: ConnectionMode) {
    this.mode = mode
    isTrusted = true
    pins { trust = PinTrust.Everything }
    listening { hurry() }
}

private suspend fun ReceiveChannel<ServerChange>.await(change: ServerChange) {
    var last = receive()
    while (last != change) last = receive()
}

private suspend fun follow(newsroom: Newsroom, connection: Connection) {
    connection.listen(resources = setOf(PAPER)).heard { changes ->
        changes.receive() shouldBe ServerChange.Listening
        newsroom.print()
        changes.await(ServerChange.Contents(PAPER))
        newsroom.offer(WRITE)
        changes.await(ServerChange.Definitions(DefinitionKind.Tool))
        val tools = connection.tools().value()
        tools.map { tool -> tool.definition.name }.toSet() shouldBe setOf("news_$WAIT", "news_$WRITE")
    }
}

private suspend fun interrupt(newsroom: Newsroom, connection: Connection) {
    withTimeout(10.seconds) {
        val call = async { connection.call("news_$WAIT", JsonObject(emptyMap())) }
        newsroom.waiting.await()
        connection.close()
        call.await().failure() shouldBe RemoteFailure.Closed
    }
}

class OwnListeningTest : FunSpec({
    test("a connection hears a server of kapi over HTTP, whichever version it speaks") {
        modes.forEach { mode ->
            val newsroom = Newsroom()
            visited(newsroom.catalog, { listenIn(mode) }) { connection -> follow(newsroom, connection) }
        }
    }

    test("a connection hears a server of kapi over a line, whichever version it speaks") {
        modes.forEach { mode ->
            val newsroom = Newsroom()
            piped(lineServer(newsroom.catalog, profile)::serve, { listenIn(mode) }) { connection ->
                follow(newsroom, connection)
            }
        }
    }

    test("what a server says goes through a server in between") {
        val newsroom = Newsroom()
        val between = catalog(jsonSchemas())
        visited(newsroom.catalog, { listenIn(ConnectionMode.Automatic) }) { near ->
            between.add(near.contribution(FAR).value()) shouldBe Outcome.Success(Unit)
            visited(between, { listenIn(ConnectionMode.Automatic) }) { connection ->
                val resources = connection.resources().value()
                val uris = resources.map { resource -> resource.definition.uri }
                connection.listen(emptySet(), uris.toSet()).heard { changes ->
                    changes.receive() shouldBe ServerChange.Listening
                    newsroom.print()
                    changes.await(ServerChange.Contents(uris.single()))
                }
            }
        }
    }

    test("a closed connection ends the calls that are open") {
        modes.forEach { mode ->
            val overHttp = Newsroom()
            visited(overHttp.catalog, { listenIn(mode) }) { connection -> interrupt(overHttp, connection) }
            val overLine = Newsroom()
            piped(lineServer(overLine.catalog, profile)::serve, { listenIn(mode) }) { connection ->
                interrupt(overLine, connection)
            }
        }
    }
})
