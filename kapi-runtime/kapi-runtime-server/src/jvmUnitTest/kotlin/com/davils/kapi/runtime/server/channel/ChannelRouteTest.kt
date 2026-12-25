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

package com.davils.kapi.runtime.server.channel

import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.fixture.statusLineOf
import com.davils.kapi.runtime.server.mount
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kapi.runtime.server.reply.reply
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlin.time.Duration.Companion.seconds

private const val ROOM: String = "/rooms/{roomId}"

private const val CRLF: String = "\r\n"

private const val PROTOCOL: String = "chat.v1"

private const val HALF: Int = 40_000

private val notes: MessageCodec<Note> = MessageCodec(Note.serializer())

private fun routes(
    path: String = ROOM,
    protocols: List<String> = emptyList(),
    handler: suspend ChannelSession<Note, Note>.() -> Unit = { },
): Routes = object : Routes {
    override val operations: List<Operation> = listOf(
        Operation(name = "getRoom", method = "GET", path = ROOM) { reply(OK) },
    )
    override val channels: List<ChannelEndpoint<*, *>> = listOf(
        ChannelEndpoint(
            name = "room",
            path = path,
            receive = notes,
            send = notes,
            protocols = protocols,
            handler = handler,
        ),
    )
}

private fun request(vararg fields: String): String =
    listOf("GET /rooms/7 HTTP/1.1", "Host: localhost", *fields, "", "").joinToString(CRLF)

private fun handshake(vararg fields: String): String = request(
    "Upgrade: websocket",
    "Connection: Upgrade",
    "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==",
    "Sec-WebSocket-Version: 13",
    *fields,
)

class ChannelRouteTest : FunSpec({
    context("a channel on the path of a GET operation") {
        test("takes the upgrades and leaves every other request to the operation")
            .config(timeout = 20.seconds) {
                listOf(ROOM, "/rooms/{room}").forEach { path ->
                    onCio(routes = { mount(routes(path)) }) { port ->
                        statusLineOf(port, request("Connection: close")) shouldContain "200"
                        statusLineOf(port, handshake()) shouldContain "101"
                    }
                }
            }

        test("refuses an upgrade without a subprotocol it speaks, which the operation never answers")
            .config(timeout = 20.seconds) {
                onCio(routes = { mount(routes(protocols = listOf(PROTOCOL))) }) { port ->
                    statusLineOf(port, handshake("Sec-WebSocket-Protocol: other")) shouldContain "400"
                    statusLineOf(port, handshake("Sec-WebSocket-Protocol: $PROTOCOL")) shouldContain "101"
                    statusLineOf(port, request("Connection: close")) shouldContain "200"
                }
            }
    }

    context("a message within maxMessageBytes") {
        test("is read although its frames together are larger than maxFrameBytes").config(timeout = 20.seconds) {
            val echo = routes { incoming.collect { note -> send(Note(note.text.length.toString())) } }
            serve(routes = { mount(echo) }) {
                createClient { install(WebSockets) }.use { sockets ->
                    sockets.webSocket("/rooms/7") {
                        send(Frame.Text("""{"text":"a"}"""))
                        incoming.receive()
                        val half = "a".repeat(HALF)
                        send(Frame.Text(fin = false, data = """{"text":"$half""".encodeToByteArray()))
                        send(Frame.Text(fin = true, data = """$half"}""".encodeToByteArray()))
                        val answer = incoming.receive() as Frame.Text

                        answer.readText() shouldBe """{"text":"${HALF * 2}"}"""
                    }
                }
            }
        }
    }
})
