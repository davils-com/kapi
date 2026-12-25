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

import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.channel.fixture.FakeSession
import com.davils.kapi.runtime.client.channel.fixture.Message
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.internal.OpenedChannel
import com.davils.kapi.runtime.core.codec.Codecs
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketChannelsConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val EVENTS: Int = 10

private const val TAKEN: Int = 2

private const val BEATS: Int = 6

private val alive: ChannelSettingsBuilder.() -> Unit = {
    pingInterval = 20.milliseconds
    pongTimeout = 100.milliseconds
    closeTimeout = 100.milliseconds
}

private fun specOf(configure: ChannelSettingsBuilder.() -> Unit): ChannelSpec<Message, Message> = ChannelSpec(
    sendSerializer = Message.serializer(),
    receiveDeserializer = Message.serializer(),
    settings = channelSettings(configure),
)

private suspend fun <T> running(
    session: FakeSession,
    configure: ChannelSettingsBuilder.() -> Unit,
    block: suspend ChannelSession<Message, Message>.() -> T,
): ChannelOutcome.Completed<T> {
    val spec = specOf(configure)
    val codec = requireNotNull(Codecs.Default.codecFor(spec.settings.mediaType))
    val outcome = ran(opened = OpenedChannel(session, protocol = null), spec = spec, codec = codec, block = block)
    return outcome.shouldBeInstanceOf<ChannelOutcome.Completed<T>>()
}

private suspend fun failureWith(configure: WebSocketChannelsConfig.() -> Unit): CallFailure {
    val exchanges = Exchanges(http = {
        followRedirects = false
        install(WebSockets) {
            maxFrameSize = ChannelSettings.Default.maxFrameBytes
            channels(configure)
        }
    })
    val outcome = exchanges.withClient { client -> client.channel(pets, specOf { }) { } }
    exchanges.urls shouldBe emptyList()
    return outcome.shouldBeInstanceOf<ChannelOutcome.Failed>().failure
}

class ChannelLimitsTest : FunSpec({
    context("a channel over queues without a limit") {
        test("is not opened, whichever of the two has none") {
            failureWith { } shouldBe CallFailure.ChannelQueuesUnbounded
            failureWith { incoming = bounded(1) } shouldBe CallFailure.ChannelQueuesUnbounded
            failureWith { outgoing = bounded(1) } shouldBe CallFailure.ChannelQueuesUnbounded
        }
    }

    context("a block that reads slowly") {
        test("holds back the peer once the capacity is full, and loses nothing").config(timeout = 20.seconds) {
            val session = FakeSession()
            repeat(EVENTS) { index ->
                session.inbound.send(Frame.Text(true, """{"text":"e$index"}""".encodeToByteArray()))
            }

            val outcome = running(session, { incomingCapacity = 1 }) {
                delay(2.seconds)
                val isUntouched = session.inbound.tryReceive().isSuccess
                session.inbound.close()
                isUntouched to incoming.toList()
            }

            val [isHeldBack, events] = outcome.value
            isHeldBack shouldBe true
            events.take(TAKEN) shouldBe listOf(Message("e0"), Message("e1"))
            events.size shouldBe EVENTS - 1
        }

        test("holds back the peer once its messages are as large as one may be").config(timeout = 20.seconds) {
            val session = FakeSession()
            val event = """{"text":"e"}"""
            repeat(EVENTS) { session.inbound.send(Frame.Text(true, event.encodeToByteArray())) }

            val outcome = running(session, { maxMessageBytes = event.length.toLong() }) {
                delay(50.milliseconds)
                val isUntouched = session.inbound.tryReceive().isSuccess
                session.inbound.close()
                isUntouched to incoming.toList().size
            }

            outcome.value shouldBe (true to EVENTS - 1)
        }
    }

    context("a peer that reads nothing") {
        test("ends a send after the ping interval and the pong timeout").config(timeout = 20.seconds) {
            val session = FakeSession(writable = 1)

            val outcome = running(session, alive) { listOf(send(Message("a")), send(Message("b")), send(Message("c"))) }

            outcome.value shouldBe listOf(true, false, false)
            outcome.close.isLocal shouldBe true
            listOf(CloseKind.Abnormal, CloseKind.InternalError).contains(outcome.close.kind) shouldBe true
        }
    }

    context("the pings of a channel") {
        test("end the channel when the peer stays silent").config(timeout = 20.seconds) {
            val outcome = running(FakeSession(), alive) { incoming.toList() }

            outcome.close shouldBe
                ChannelClose(code = CloseKind.InternalError.code, reason = "Ping timeout", isLocal = true)
        }

        test("keep a channel open whose peer answers").config(timeout = 20.seconds) {
            val session = FakeSession()
            val patient: ChannelSettingsBuilder.() -> Unit = {
                alive()
                pongTimeout = 5.seconds
            }

            val outcome = running(session, patient) {
                repeat(BEATS) {
                    val ping = session.sent.receive().shouldBeInstanceOf<Frame.Ping>()
                    session.inbound.send(Frame.Pong(ping.data))
                }
                send(Message("a"))
            }

            outcome.value shouldBe true
            outcome.close.kind shouldBe CloseKind.Normal
        }

        test("spare a channel whose block reads slowly").config(timeout = 20.seconds) {
            val session = FakeSession()
            repeat(EVENTS) { session.inbound.send(Frame.Text(true, """{"text":"e"}""".encodeToByteArray())) }

            val slow: ChannelSettingsBuilder.() -> Unit = {
                alive()
                incomingCapacity = 1
            }

            val outcome = running(session, slow) {
                delay(300.milliseconds)
                send(Message("a"))
            }

            outcome.value shouldBe true
            outcome.close.kind shouldBe CloseKind.Normal
        }

        test("of the peer are answered with their own data").config(timeout = 20.seconds) {
            val session = FakeSession()
            session.inbound.send(Frame.Ping("beat".encodeToByteArray()))

            running(session, { pingInterval = Duration.ZERO }) {
                val pong = session.sent.receive().shouldBeInstanceOf<Frame.Pong>()
                pong.data.decodeToString() shouldBe "beat"
            }
        }
    }
})
