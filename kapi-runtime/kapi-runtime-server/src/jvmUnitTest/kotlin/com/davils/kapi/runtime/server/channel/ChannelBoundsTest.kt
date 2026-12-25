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

import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.channel
import com.davils.kapi.runtime.server.channel.fixture.WireClient
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.bound
import com.davils.kapi.runtime.server.fixture.engines
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kore.core.failure.attempted
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.server.application.install
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.ktor.server.websocket.WebSockets
import io.ktor.websocket.WebSocketDeflateExtension
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val PATH: String = "/room"

private const val LARGE: Int = 60_000

private const val MESSAGES: Int = 200

private const val HELLO: String = """{"text":"hello"}"""

private val brief: Duration = 200.milliseconds

private val notes: MessageCodec<Note> = MessageCodec(Note.serializer())

private fun room(
    limits: ChannelLimits = ChannelLimits.Default,
    handler: suspend ChannelSession<Note, Note>.() -> Unit = { receive() },
): ChannelEndpoint<Note, Note> = ChannelEndpoint(
    name = "room",
    path = PATH,
    receive = notes,
    send = notes,
    limits = limits,
    handler = handler,
)

private suspend fun refusalOf(
    limits: ChannelLimits = ChannelLimits.Default,
    sockets: WebSockets.WebSocketOptions.() -> Unit,
): Throwable? {
    var failure: Throwable? = null
    testApplication {
        application {
            install(Kapi)
            install(WebSockets, sockets)
            routing { failure = runCatching { channel(room(limits)) }.exceptionOrNull() }
        }
        startApplication()
    }
    return failure
}

private suspend fun admitted(port: Int) {
    while (" 101" !in WireClient(port).use { client -> client.opened(PATH) }) delay(1.milliseconds)
}

class ChannelBoundsTest : FunSpec({
    context("mounting a channel") {
        test("is refused when a queue of the plugin is unlimited, with the setting to change") {
            val both = refusalOf { maxFrameSize = LARGE.toLong() }
            val outgoing = refusalOf {
                maxFrameSize = LARGE.toLong()
                channels { incoming = bounded(1) }
            }

            both.shouldBeInstanceOf<IllegalArgumentException>()
            both.message.orEmpty() shouldContain "channels { incoming = bounded(16); outgoing = bounded(16) }"
            outgoing.shouldBeInstanceOf<IllegalArgumentException>()
        }

        test("is refused when the plugin has an extension, unless the channel allows it") {
            val extended: WebSockets.WebSocketOptions.() -> Unit = {
                bound(ChannelLimits.Default)
                extensions { install(WebSocketDeflateExtension) }
            }

            refusalOf(sockets = extended).shouldBeInstanceOf<IllegalArgumentException>()
            refusalOf(channelLimits { isExtensionAllowed = true }, extended) shouldBe null
        }
    }

    context("a client that sends faster than the handler receives") {
        engines.forEach { [engine, serving] ->
            test("is held back on $engine").config(timeout = 20.seconds) {
                val written = AtomicInteger()
                serving(
                    {
                        channel(
                            room {
                                receive()
                                awaitCancellation()
                            },
                        )
                    },
                ) { port ->
                    WireClient(port).use { client ->
                        client.opened(PATH) shouldStartWith "HTTP/1.1 101"
                        val sending = async {
                            attempted {
                                repeat(MESSAGES) {
                                    client.send("""{"text":"${"x".repeat(LARGE)}"}""")
                                    written.incrementAndGet()
                                }
                            }
                        }
                        withTimeoutOrNull(2.seconds) { sending.join() }
                        client.close()
                        sending.await()
                    }
                }

                written.get() shouldBeLessThan MESSAGES
            }
        }
    }

    context("a client that reads nothing") {
        engines.forEach { [engine, serving] ->
            test("ends a send after the ping interval and the timeout, and loses its connection on $engine") {
                val failed = CompletableDeferred<Throwable>()
                val limits = channelLimits {
                    pingInterval = brief
                    timeout = brief
                }
                val handler: suspend ChannelSession<Note, Note>.() -> Unit = {
                    failed.complete(
                        shouldThrow<ClosedSendChannelException> {
                            repeat(MESSAGES) { send(Note("x".repeat(LARGE))) }
                        },
                    )
                }
                serving({ channel(room(limits, handler)) }) { port ->
                    WireClient(port).use { client ->
                        client.opened(PATH)

                        val failure = withTimeoutOrNull(10.seconds) { failed.await() }
                        failure.shouldBeInstanceOf<ClosedSendChannelException>()
                        delay(brief)
                        withTimeoutOrNull(10.seconds) { client.rest() }.shouldBeInstanceOf<Int>()
                    }
                }
            }
        }

        test("that never answers a close gives its place free after the timeout") {
            val limits = channelLimits {
                timeout = brief
                maxSessions = 1
            }
            onCio(routes = { channel(room(limits) { send(Note("last")) }) }) { port ->
                WireClient(port).use { client ->
                    client.opened(PATH)
                    client.read().decodeToString() shouldBe """{"text":"last"}"""

                    WireClient(port).use { next -> next.opened(PATH) shouldStartWith "HTTP/1.1 503" }
                    withTimeoutOrNull(10.seconds) { admitted(port) } shouldBe Unit
                }
            }
        }
    }

    context("a handler that waits for something else than its client") {
        test("is cancelled once its client left and the grace is over") {
            val ended = CompletableDeferred<Unit>()
            val limits = channelLimits { handlerGrace = brief }
            val handler: suspend ChannelSession<Note, Note>.() -> Unit = {
                try {
                    receive()
                    awaitCancellation()
                } finally {
                    ended.complete(Unit)
                }
            }
            onCio(routes = { channel(room(limits, handler)) }) { port ->
                WireClient(port).use { client ->
                    client.opened(PATH)
                    client.send(HELLO)
                    withTimeoutOrNull(brief) { ended.await() } shouldBe null
                }
                withTimeoutOrNull(10.seconds) { ended.await() } shouldBe Unit
            }
        }

        test("keeps running as long as its grace is infinite") {
            val ended = CompletableDeferred<Unit>()
            val limits = channelLimits { handlerGrace = Duration.INFINITE }
            val handler: suspend ChannelSession<Note, Note>.() -> Unit = {
                receive()
                receive()
                delay(brief * 2)
                ended.complete(Unit)
            }
            onCio(routes = { channel(room(limits, handler)) }) { port ->
                WireClient(port).use { client -> client.opened(PATH) }
                withTimeoutOrNull(10.seconds) { ended.await() } shouldBe Unit
            }
        }
    }

    context("a channel that serves as many clients as it may") {
        test("refuses the next handshake with 503 until one of them leaves") {
            val limits = channelLimits { maxSessions = 1 }
            val started = CompletableDeferred<Unit>()
            val handler: suspend ChannelSession<Note, Note>.() -> Unit = {
                started.complete(Unit)
                receive()
            }
            onCio(routes = { channel(room(limits, handler)) }) { port ->
                WireClient(port).use { first ->
                    first.opened(PATH) shouldStartWith "HTTP/1.1 101"
                    started.await()
                    WireClient(port).use { second -> second.opened(PATH) shouldStartWith "HTTP/1.1 503" }
                }

                withTimeoutOrNull(10.seconds) { admitted(port) } shouldBe Unit
            }
        }
    }
})
