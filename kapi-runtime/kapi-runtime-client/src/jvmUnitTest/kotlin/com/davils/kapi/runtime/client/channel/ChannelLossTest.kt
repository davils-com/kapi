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

package com.davils.kapi.runtime.client.channel

import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.channel.fixture.Line
import com.davils.kapi.runtime.client.channel.fixture.clientOf
import com.davils.kapi.runtime.client.channel.fixture.closeCodeAfterMessage
import com.davils.kapi.runtime.client.channel.fixture.socketClient
import com.davils.kapi.runtime.client.channel.fixture.withServer
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.java.Java
import io.ktor.server.routing.Route
import io.ktor.server.websocket.webSocketRaw
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.readReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import java.nio.ByteBuffer
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val PATH: String = "/lines"

private const val MESSAGES: Int = 40

private const val LENGTH: Int = 65_536

private const val APPLICATION: Int = 4_000

private const val FINAL_TEXT: Int = 0x81

private const val LONG_LENGTH: Byte = 127

private val lines = apiCall(operation = "lines", method = "GET") { path(PATH) }

private fun specOf(configure: ChannelSettingsBuilder.() -> Unit = {}): ChannelSpec<Line, Line> = ChannelSpec(
    sendSerializer = Line.serializer(),
    receiveDeserializer = Line.serializer(),
    settings = channelSettings(configure),
)

private fun headOf(length: Long): ByteArray {
    val head = ByteBuffer.allocate(Short.SIZE_BYTES + Long.SIZE_BYTES)
    head.put(FINAL_TEXT.toByte())
    head.put(LONG_LENGTH)
    head.putLong(length)
    return head.array()
}

private fun Route.slowReader(heard: CompletableDeferred<Pair<Int, Int?>>) {
    webSocketRaw(PATH) {
        var count = 0
        var close: CloseReason? = null
        for (frame in incoming) {
            count += 1.takeIf { frame is Frame.Text && frame.fin } ?: 0
            close = (frame as? Frame.Close)?.readReason() ?: close
            delay(2.milliseconds)
        }
        close?.let { reason -> outgoing.send(Frame.Close(reason)) }
        flush()
        heard.complete(count to close?.run { code.toInt() })
    }
}

class ChannelLossTest : FunSpec({
    context("the messages of a channel whose peer reads slowly") {
        test("all arrive before the close when the block returns").config(timeout = 20.seconds) {
            val heard = CompletableDeferred<Pair<Int, Int?>>()

            val outcome = withServer(routes = { slowReader(heard) }) { client ->
                val ended = client.channel(lines, specOf()) {
                    repeat(MESSAGES) { send(Line("x".repeat(LENGTH))) shouldBe true }
                }
                heard.await() shouldBe (MESSAGES to CloseKind.Normal.code)
                ended
            }

            outcome.shouldBeInstanceOf<ChannelOutcome.Completed<Unit>>().close shouldBe
                ChannelClose(code = CloseKind.Normal.code, isLocal = true)
        }

        test("all arrive before the close on the Java engine").config(timeout = 20.seconds) {
            val heard = CompletableDeferred<Pair<Int, Int?>>()

            val outcome = withServer(engine = Java, routes = { slowReader(heard) }) { client ->
                val ended = client.channel(lines, specOf()) {
                    repeat(MESSAGES) { send(Line("x".repeat(LENGTH))) shouldBe true }
                }
                heard.await() shouldBe (MESSAGES to CloseKind.Normal.code)
                ended
            }

            outcome.shouldBeInstanceOf<ChannelOutcome.Completed<Unit>>().close shouldBe
                ChannelClose(code = CloseKind.Normal.code, isLocal = true)
        }

        test("all arrive before the close when the block fails").config(timeout = 20.seconds) {
            val heard = CompletableDeferred<Pair<Int, Int?>>()

            withServer(routes = { slowReader(heard) }) { client ->
                shouldThrow<IllegalStateException> {
                    client.channel(lines, specOf()) {
                        repeat(MESSAGES) { send(Line("x".repeat(LENGTH))) }
                        error("the block failed")
                    }
                }.message shouldBe "the block failed"
                heard.await() shouldBe (MESSAGES to CloseKind.InternalError.code)
            }
        }

        test("count as cut off when the peer never takes them within the time to close").config(timeout = 20.seconds) {
            val outcome = withServer(routes = { webSocketRaw(PATH) { awaitCancellation() } }) { client ->
                client.channel(lines, specOf { closeTimeout = 100.milliseconds }) { send(Line("lost")) }
            }

            outcome.shouldBeInstanceOf<ChannelOutcome.Completed<Boolean>>().close shouldBe
                ChannelClose(code = CloseKind.Abnormal.code, isLocal = true)
        }
    }

    context("a channel its own block closes") {
        test("still hands over the last messages of the peer").config(timeout = 20.seconds) {
            val outcome = withServer(
                routes = {
                    webSocketRaw(PATH) {
                        for (frame in incoming) {
                            if (frame is Frame.Close) {
                                delay(50.milliseconds)
                                outgoing.send(Frame.Text("""{"text":"last"}"""))
                                outgoing.send(Frame.Close(CloseReason(APPLICATION.toShort(), "done")))
                            }
                        }
                        flush()
                    }
                },
            ) { client ->
                client.channel(lines, specOf()) {
                    close(code = APPLICATION, reason = "done")
                    incoming.toList()
                }
            }
            val completed = outcome.shouldBeInstanceOf<ChannelOutcome.Completed<List<Line>>>()

            completed.value shouldBe listOf(Line("last"))
            completed.close shouldBe ChannelClose(code = APPLICATION, reason = "done", isLocal = true)
        }

        test("reports the close of a peer that refused what it was sent").config(timeout = 20.seconds) {
            val outcome = withServer(
                routes = {
                    webSocketRaw(PATH) {
                        incoming.receive()
                        outgoing.send(Frame.Close(CloseReason(CloseReason.Codes.TOO_BIG, "")))
                        flush()
                    }
                },
            ) { client -> client.channel(lines, specOf()) { send(Line("refused")) } }

            outcome.shouldBeInstanceOf<ChannelOutcome.Completed<Boolean>>().close.kind shouldBe CloseKind.TooBig
        }
    }

    context("a frame larger than the client reads") {
        test("closes the channel with 1009 before the frame arrives, named as a close of the client")
            .config(timeout = 20.seconds) {
                val head = headOf(ChannelSettings.Default.maxFrameBytes + 1)
                val [outcome, heard] = closeCodeAfterMessage(head) { port ->
                    socketClient().use { http ->
                        val client = clientOf(http = http, port = port, timeout = null)
                        client.channel(lines, specOf()) {
                            send(Line("ready"))
                            incoming.toList()
                        }
                    }
                }

                outcome.shouldBeInstanceOf<ChannelOutcome.Completed<List<Line>>>().close shouldBe
                    ChannelClose(code = CloseKind.TooBig.code, isLocal = true)
                heard shouldBe CloseKind.TooBig.code
            }
    }

    context("a message in several frames") {
        test("is read although its frames together are larger than maxFrameBytes").config(timeout = 20.seconds) {
            val part = "x".repeat(ChannelSettings.Default.maxFrameBytes.toInt() - 1)
            val outcome = withServer(
                routes = {
                    webSocketRaw(PATH) {
                        val parts = listOf("""{"text":"""", part, part, """"}""").map(String::encodeToByteArray)
                        parts.forEachIndexed { index, data ->
                            outgoing.send(Frame.Text(fin = index == parts.lastIndex, data = data))
                        }
                        incoming.receiveCatching()
                    }
                },
            ) { client -> client.channel(lines, specOf()) { incoming.first() } }

            outcome.shouldBeInstanceOf<ChannelOutcome.Completed<Line>>().value shouldBe Line(part + part)
        }
    }
})
