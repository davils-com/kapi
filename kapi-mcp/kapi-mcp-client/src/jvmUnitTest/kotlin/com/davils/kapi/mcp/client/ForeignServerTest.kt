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

import com.davils.kapi.mcp.client.fixture.LATEST
import com.davils.kapi.mcp.client.fixture.STATELESS
import com.davils.kapi.mcp.client.fixture.exercise
import com.davils.kapi.mcp.client.fixture.foreignNotes
import com.davils.kapi.mcp.client.fixture.piped
import io.kotest.core.spec.style.FunSpec
import io.modelcontextprotocol.kotlin.sdk.server.StdioServerTransport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.io.Sink
import kotlinx.io.Source

private suspend fun serve(input: Source, output: Sink) {
    val ended = CompletableDeferred<Unit>()
    val server = foreignNotes()
    val session = server.createSession(StdioServerTransport(input, output))
    session.onClose { ended.complete(Unit) }
    ended.await()
    server.close()
}

class ForeignServerTest : FunSpec({
    test("a connection reaches a server that is not of kapi, whichever version it speaks") {
        mapOf(ConnectionMode.Automatic to STATELESS, ConnectionMode.Handshake to LATEST).forEach { [mode, version] ->
            piped(::serve, { this.mode = mode }) { connection ->
                exercise(connection = connection, version = version, number = "1.5")
            }
        }
    }
})
