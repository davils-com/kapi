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
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.websocket.ChannelOverflowException
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.FrameTooBigException
import io.ktor.websocket.ProtocolViolationException
import io.ktor.websocket.readReason
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val FRAME: Long = 16

private const val OWN: Int = 4_001

private const val REASON: String = "gone"

private const val BROKEN: String = "broken"

private const val LONG: String = "longer than a frame"

private val quick: ChannelSettingsBuilder.() -> Unit = { closeTimeout = 50.milliseconds }

private fun text(message: String): Frame = Frame.Text(true, """{"text":"$message"}""".encodeToByteArray())

private suspend fun <T> running(
    opened: OpenedChannel,
    configure: ChannelSettingsBuilder.() -> Unit = quick,
    block: suspend ChannelSession<Message, Message>.() -> T,
): ChannelOutcome.Completed<T> {
    val spec = ChannelSpec(
        sendSerializer = Message.serializer(),
        receiveDeserializer = Message.serializer(),
        settings = channelSettings(configure),
    )
    val codec = requireNotNull(Codecs.Default.codecFor(spec.settings.mediaType))
    val outcome = ran(opened = opened, spec = spec, codec = codec, block = block)
    return outcome.shouldBeInstanceOf<ChannelOutcome.Completed<T>>()
}

private suspend fun received(
    session: FakeSession,
    isManaged: Boolean = false,
    configure: ChannelSettingsBuilder.() -> Unit = quick,
): ChannelOutcome.Completed<List<Message>> =
    running(OpenedChannel(session = session, protocol = null, isManaged = isManaged), configure) { incoming.toList() }

private fun closes(session: FakeSession): List<Int?> {
    val frames = session.frames().filterIsInstance<Frame.Close>()
    return frames.map { frame -> frame.readReason()?.run { code.toInt() } }
}

class ChannelEndingTest : FunSpec({
    context("a connection that breaks") {
        test("closes with the code of what the engine refused, and as abnormal for any other reason") {
            val causes = listOf(
                FrameTooBigException(FRAME) to CloseKind.TooBig,
                ProtocolViolationException("mask") to CloseKind.ProtocolError,
                ChannelOverflowException("full") to CloseKind.PolicyViolation,
                IOException("reset") to CloseKind.Abnormal,
            )

            val outcomes = causes.map { [cause, _] ->
                val session = FakeSession()
                session.inbound.send(text("a"))
                session.inbound.close(cause)
                received(session)
            }

            outcomes.map { outcome -> outcome.value } shouldBe List(causes.size) { listOf(Message("a")) }
            outcomes.map { outcome -> outcome.close.kind } shouldBe causes.map { [_, kind] -> kind }
        }

        test("takes no message any more") {
            val session = FakeSession()
            session.sent.close()

            running(OpenedChannel(session, protocol = null)) { send(Message("a")) }.value shouldBe false
        }
    }

    context("a frame longer than the limit") {
        val limited: ChannelSettingsBuilder.() -> Unit = {
            quick()
            maxFrameBytes = FRAME
        }

        test("closes the channel, and nothing after it is delivered") {
            val session = FakeSession()
            listOf("a", LONG, "b").forEach { message -> session.inbound.send(text(message)) }

            val outcome = received(session, configure = limited)

            outcome.value shouldBe listOf(Message("a"))
            outcome.close shouldBe ChannelClose(code = CloseKind.TooBig.code, isLocal = true)
            closes(session) shouldBe listOf(CloseKind.TooBig.code)
        }

        test("is a message like any other when the engine joins the frames itself") {
            val session = FakeSession()
            session.inbound.send(text(LONG))
            session.inbound.close()

            received(session = session, isManaged = true, configure = limited).value shouldBe listOf(Message(LONG))
        }
    }

    context("an engine that keeps the connection alive itself") {
        test("needs no pings of the channel, so a silent peer does not end it") {
            val session = FakeSession()
            val opened = OpenedChannel(session = session, protocol = "chat", isManaged = true)
            val eager: ChannelSettingsBuilder.() -> Unit = {
                quick()
                pingInterval = 5.milliseconds
                pongTimeout = 5.milliseconds
            }

            val outcome = running(opened, eager) {
                withTimeoutOrNull(100.milliseconds) { incoming.toList() }
                toString()
            }

            outcome.value shouldBe "ChannelSession(chat)"
            outcome.close.kind shouldBe CloseKind.Normal
            session.frames().filterIsInstance<Frame.Ping>() shouldBe emptyList()
        }
    }

    context("a peer that closes with a code no frame may carry") {
        test("is not answered with that code") {
            val session = FakeSession()
            session.inbound.send(Frame.Close(CloseReason(code = CloseKind.Abnormal.code.toShort(), message = "")))

            received(session).close shouldBe ChannelClose(code = CloseKind.Abnormal.code)
            closes(session) shouldBe emptyList()
        }
    }

    context("a close of the block") {
        test("counts as confirmed without an answer only when the engine hides the answer of the peer") {
            val outcomes = listOf(false, true).map { isFramed ->
                val session = FakeSession(answer = { null })
                running(OpenedChannel(session = session, protocol = null, isFramed = isFramed)) { }
            }

            outcomes.map { outcome -> outcome.close.kind } shouldBe listOf(CloseKind.Normal, CloseKind.Abnormal)
        }

        test("is not confirmed by a connection that was cut") {
            val session = FakeSession(answer = { null })
            val opened = OpenedChannel(session = session, protocol = null, isFramed = false)

            running(opened) { session.cancel() }.close shouldBe
                ChannelClose(code = CloseKind.Abnormal.code, isLocal = true)
        }

        test("ends with the code the peer refuses it with, unless no frame may carry that code") {
            val codes = listOf(OWN, CloseKind.Abnormal.code)

            val outcomes = codes.map { code ->
                val session = FakeSession(answer = { Frame.Close(CloseReason(code = code.toShort(), message = "")) })
                running(OpenedChannel(session, protocol = null)) { }
            }

            outcomes.map { outcome -> outcome.close } shouldBe listOf(
                ChannelClose(code = OWN),
                ChannelClose(code = CloseKind.Abnormal.code, isLocal = true),
            )
        }
    }

    context("a part of the block that is cancelled") {
        test("still closes the channel with the code it asks for") {
            val session = FakeSession()

            val outcome = running(OpenedChannel(session, protocol = null)) {
                coroutineScope {
                    val part = launch {
                        cancel()
                        close(code = OWN, reason = REASON)
                    }
                    part.join()
                }
                incoming.toList()
            }

            outcome.close shouldBe ChannelClose(code = OWN, reason = REASON, isLocal = true)
            closes(session) shouldBe listOf(OWN)
        }
    }

    context("a block that does not return") {
        test("closes the channel as an internal error when it throws, and passes its failure on") {
            val session = FakeSession()

            val failure = shouldThrow<IllegalStateException> {
                running(OpenedChannel(session, protocol = null)) { error(BROKEN) }
            }

            failure.message shouldBe BROKEN
            closes(session) shouldBe listOf(CloseKind.InternalError.code)
        }

        test("ends the connection at once when its caller gives up") {
            val session = FakeSession()

            val outcome = withTimeoutOrNull(20.milliseconds) {
                running(OpenedChannel(session, protocol = null), { closeTimeout = 10.seconds }) { awaitCancellation() }
            }

            outcome shouldBe null
            closes(session) shouldBe emptyList()
        }

        test("waits no longer for the peer once its caller gives up, although it threw before") {
            val session = FakeSession(writable = 0)
            val started = TimeSource.Monotonic.markNow()

            val outcome = withTimeoutOrNull(100.milliseconds) {
                running(OpenedChannel(session, protocol = null), { closeTimeout = 30.seconds }) { error(BROKEN) }
            }

            outcome shouldBe null
            started.elapsedNow() shouldBeLessThan 10.seconds
        }
    }
})
