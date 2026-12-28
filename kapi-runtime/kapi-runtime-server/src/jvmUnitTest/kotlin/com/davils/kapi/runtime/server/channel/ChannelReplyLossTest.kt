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

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.server.channel.fixture.FakeSession
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.requestOf
import com.davils.kapi.runtime.server.internal.TypedSession
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.ktor.websocket.Frame
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val ROUNDS: Int = 50

private val pause: Duration = 20.milliseconds
private val patience: Duration = 10.seconds

private val notes: MessageCodec<Note> = MessageCodec(Note.serializer())

private val numbered: Correlation<Note, Note> = Correlation(
    sent = { note -> note.text.substringAfter(delimiter = "ask ", missingDelimiterValue = "").ifEmpty { null } },
    received = { note -> note.text.substringAfter(delimiter = "late ", missingDelimiterValue = "").ifEmpty { null } },
)

private fun sessionOf(session: FakeSession): TypedSession<Note, Note> {
    val endpoint = ChannelEndpoint(
        name = "room",
        path = "/room",
        receive = notes,
        send = notes,
        correlation = numbered,
    ) { }
    return TypedSession(
        session = session,
        request = requestOf(),
        protocol = null,
        endpoint = endpoint,
        codecs = Codecs.Default,
    )
}

private fun FakeSession.arrive(text: String) {
    inbound.trySend(Frame.Text("""{"text":"$text"}"""))
}

class ChannelReplyLossTest : FunSpec({
    coroutineTestScope = true

    context("a request that times out") {
        test("loses no message that arrives at the moment of its timeout, and keeps their order") {
            val session = FakeSession()
            val typed = sessionOf(session)
            val received = mutableListOf<String>()

            coroutineScope {
                repeat(ROUNDS) { round ->
                    val arriving = async {
                        delay(pause)
                        session.arrive("$round")
                    }
                    yield()
                    typed.request(Note("ask $round"), pause) shouldBe ChannelReply.TimedOut
                    arriving.await()
                    received += withTimeoutOrNull(patience) { typed.receive() }?.text.orEmpty()
                }
            }

            received shouldContainExactly List(ROUNDS) { round -> "$round" }
        }

        test("leaves a late reply to the next receive, in order with the others") {
            val session = FakeSession()
            val typed = sessionOf(session)

            typed.request(Note("ask 1"), pause) shouldBe ChannelReply.TimedOut
            listOf("event", "late 1", "late 2").forEach(session::arrive)
            val answered = typed.request(Note("ask 2"), patience)

            answered shouldBe ChannelReply.Received(Note("late 2"))
            typed.receive() shouldBe Note("event")
            typed.receive() shouldBe Note("late 1")
        }
    }
})
