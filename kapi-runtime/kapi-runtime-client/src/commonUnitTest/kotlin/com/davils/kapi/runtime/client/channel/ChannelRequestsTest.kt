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

import com.davils.kapi.runtime.client.channel.fixture.FakeSession
import com.davils.kapi.runtime.client.channel.fixture.Message
import com.davils.kapi.runtime.client.internal.OpenedChannel
import com.davils.kapi.runtime.core.codec.Codecs
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val BURST: Int = 5

private const val PING: String = "ping"

private const val PONG: String = "pong"

private val byId: Correlation<Message, Message> =
    Correlation(sent = { message -> message.id }, received = { message -> message.id })

private fun text(message: String): Frame = Frame.Text(true, message.encodeToByteArray())

private fun reply(id: String): Frame = text("""{"text":"$PONG","id":"$id"}""")

private fun answered(id: String): ChannelReply<Message> = ChannelReply.Received(Message(text = PONG, id = id))

private suspend fun <T> running(
    session: FakeSession,
    settings: ChannelSettings = ChannelSettings.Default,
    block: suspend ChannelSession<Message, Message>.() -> T,
): ChannelOutcome.Completed<T> {
    val spec = ChannelSpec(
        sendSerializer = Message.serializer(),
        receiveDeserializer = Message.serializer(),
        settings = settings,
        correlation = byId,
    )
    val codec = requireNotNull(Codecs.Default.codecFor(settings.mediaType))
    val outcome = ran(opened = OpenedChannel(session, protocol = null), spec = spec, codec = codec, block = block)
    return outcome.shouldBeInstanceOf<ChannelOutcome.Completed<T>>()
}

private suspend fun ChannelSession<Message, Message>.asked(session: FakeSession, id: String): ChannelReply<Message> =
    coroutineScope {
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { request(Message(text = PING, id = id), 5.seconds) }
        session.inbound.send(reply(id))
        waiting.await()
    }

class ChannelRequestsTest : FunSpec({
    context("a request its caller gives up") {
        test("frees its place, so that more than the pending limit never lock out the next one") {
            val session = FakeSession()

            val outcome = running(session) {
                repeat(ChannelSettings.Default.maxPendingRequests + 1) { index ->
                    withTimeoutOrNull(1.milliseconds) { request(Message(text = PING, id = "n$index"), 5.seconds) }
                }
                asked(session, "p")
            }

            outcome.value shouldBe answered("p")
        }

        test("frees its id at once") {
            val session = FakeSession()

            val outcome = running(session) {
                withTimeoutOrNull(1.milliseconds) { request(Message(text = PING, id = "1"), 5.seconds) }
                asked(session, "1")
            }

            outcome.value shouldBe answered("1")
        }
    }

    context("a request with the id of one that still waits") {
        test("is refused, and the first one still gets its reply") {
            val session = FakeSession()

            val outcome = running(session) {
                coroutineScope {
                    val first = async(start = CoroutineStart.UNDISPATCHED) {
                        request(Message(text = PING, id = "1"), 5.seconds)
                    }
                    val second = request(Message(text = PING, id = "1"), 5.seconds)
                    session.inbound.send(reply("1"))
                    listOf(first.await(), second)
                }
            }

            outcome.value shouldBe listOf(answered("1"), ChannelReply.Refused)
        }
    }

    context("a reply that comes too late") {
        test("is dropped, so that nobody has to collect the incoming messages").config(timeout = 20.seconds) {
            val session = FakeSession()
            val late = ChannelSettings.Default.incomingCapacity + 1

            val outcome = running(session) {
                repeat(late) { index -> request(Message(text = PING, id = "l$index"), 1.milliseconds) }
                repeat(late) { index -> session.inbound.send(reply("l$index")) }
                val found = asked(session, "p")
                session.inbound.close()
                found to incoming.toList()
            }

            outcome.value shouldBe (answered("p") to emptyList())
        }
    }

    context("requests from the collector of the incoming messages") {
        test("are answered after a burst beyond the capacity").config(timeout = 20.seconds) {
            val session = FakeSession()
            val burst = ChannelSettings.Default.incomingCapacity + 40
            repeat(burst) { index -> session.inbound.send(text("""{"text":"e$index"}""")) }

            val outcome = coroutineScope {
                val peer = launch {
                    for (frame in session.sent) {
                        val asked = (frame as? Frame.Text)?.readText()
                        val answer = asked?.replace(oldValue = PING, newValue = PONG)
                        answer?.let { message -> session.inbound.send(text(message)) }
                    }
                }
                val ended = running(session) {
                    val replies = incoming.take(burst).map { event ->
                        request(Message(text = PING, id = event.text), 5.seconds)
                    }
                    replies.toList()
                }
                peer.cancel()
                ended
            }

            outcome.value shouldBe List(burst) { index -> answered("e$index") }
        }

        test("close the channel as a broken policy once too many messages wait").config(timeout = 20.seconds) {
            val session = FakeSession()
            val tiny = channelSettings {
                incomingCapacity = 1
                maxHeldMessages = 1
            }

            val outcome = running(session, tiny) {
                coroutineScope {
                    val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                        request(Message(text = PING, id = "1"), 5.seconds)
                    }
                    repeat(3) { index -> session.inbound.send(text("""{"text":"e$index"}""")) }
                    waiting.await()
                }
            }

            outcome.value shouldBe ChannelReply.Closed
            outcome.close shouldBe ChannelClose(code = CloseKind.PolicyViolation.code, isLocal = true)
        }

        test("close the channel once the waiting messages are too large together").config(timeout = 20.seconds) {
            val session = FakeSession()
            val event = """{"text":"a longer event"}"""
            val tiny = channelSettings { maxMessageBytes = event.length.toLong() }

            val outcome = running(session, tiny) {
                coroutineScope {
                    val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                        request(Message(text = PING, id = "1"), 5.seconds)
                    }
                    repeat(BURST) { session.inbound.send(text(event)) }
                    waiting.await()
                }
            }

            outcome.value shouldBe ChannelReply.Closed
            outcome.close shouldBe ChannelClose(code = CloseKind.PolicyViolation.code, isLocal = true)
        }
    }
})
