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

import com.davils.kapi.runtime.server.channel
import com.davils.kapi.runtime.server.channel.fixture.WireClient
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kore.core.failure.attempted
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val PATH: String = "/room"

private const val HELLO: String = """{"text":"hello"}"""

private const val LEAVE: String = """{"text":"leave"}"""

private const val TRIES: Int = 100

private val brief: Duration = 200.milliseconds

private val notes: MessageCodec<Note> = MessageCodec(Note.serializer())

private fun room(
    limits: ChannelLimits = ChannelLimits.Default,
    handler: suspend ChannelSession<Note, Note>.() -> Unit,
): ChannelEndpoint<Note, Note> = ChannelEndpoint(
    name = "room",
    path = PATH,
    receive = notes,
    send = notes,
    limits = limits,
    handler = handler,
)

private suspend fun ChannelSession<Note, Note>.failureOfSend(): Throwable? =
    attempted { repeat(TRIES) { send(Note("x")) } }.exceptionOrNull()

private suspend fun failureAfter(
    limits: ChannelLimits = ChannelLimits.Default,
    end: suspend ChannelSession<Note, Note>.() -> Unit,
    client: suspend (WireClient) -> Unit = { },
): Throwable? {
    val failure = CompletableDeferred<Throwable?>()
    val handler: suspend ChannelSession<Note, Note>.() -> Unit = {
        end()
        failure.complete(failureOfSend())
    }
    val seen = CompletableDeferred<Throwable?>()
    onCio(routes = { channel(room(limits, handler)) }) { port ->
        WireClient(port).use { wire ->
            wire.opened(PATH)
            client(wire)
            seen.complete(withTimeoutOrNull(5.seconds) { failure.await() })
        }
    }
    return seen.await()
}

class ChannelSendTest : FunSpec({
    context("a send on a channel that is closed") {
        test("throws what the documentation names, whoever closed it") {
            failureAfter(end = { close() }).shouldBeInstanceOf<ClosedSendChannelException>()
            failureAfter(end = { receive() }, client = WireClient::close)
                .shouldBeInstanceOf<ClosedSendChannelException>()
        }

        test("throws the same after the client stopped answering pings") {
            val limits = channelLimits {
                pingInterval = brief
                timeout = brief
            }

            failureAfter(limits, end = { receive() }).shouldBeInstanceOf<ClosedSendChannelException>()
        }

        test("is cancelled when its own caller is") {
            val failure = CompletableDeferred<Throwable?>()
            onCio(
                routes = {
                    channel(
                        room {
                            coroutineScope {
                                val sending = launch {
                                    cancel()
                                    failure.complete(shouldThrowAny { send(Note("x")) })
                                }
                                sending.join()
                            }
                        },
                    )
                },
            ) { port ->
                WireClient(port).use { client ->
                    client.opened(PATH)
                    client.rest()
                }
            }

            withTimeoutOrNull(5.seconds) { failure.await() }.shouldBeInstanceOf<CancellationException>()
        }
    }

    context("a participant that leaves") {
        test("does not end the channel of another one that sends to all") {
            val members = CopyOnWriteArrayList<ChannelSession<Note, Note>>()
            val left = CompletableDeferred<Unit>()
            val handler: suspend ChannelSession<Note, Note>.() -> Unit = {
                members += this
                incoming.takeWhile { note -> note.text != "leave" }.collect { note ->
                    members.forEach { member ->
                        try {
                            member.send(note)
                        } catch (_: ClosedSendChannelException) {
                            members -= member
                        }
                    }
                }
                left.complete(Unit)
                delay(1.seconds)
            }
            onCio(routes = { channel(room(handler = handler)) }) { port ->
                WireClient(port).use { alice ->
                    alice.opened(PATH)
                    WireClient(port).use { bob ->
                        bob.opened(PATH)
                        bob.send(LEAVE)
                        left.await()
                    }
                    delay(brief)

                    repeat(2) {
                        alice.send(HELLO)
                        alice.read().decodeToString() shouldBe HELLO
                    }
                }
            }

            members.size shouldBe 1
        }
    }
})
