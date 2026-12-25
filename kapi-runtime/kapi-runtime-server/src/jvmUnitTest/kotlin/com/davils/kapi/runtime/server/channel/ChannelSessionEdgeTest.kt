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
import io.kotest.matchers.shouldBe
import io.ktor.websocket.Frame
import kotlinx.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val FAILING: String = "failing"

private const val ID: String = "1"

private const val REPLY: String = "$ID:reply"

private const val LIMIT: Int = 16

private val waiting: Duration = 5.seconds

private val notes: MessageCodec<Note> = MessageCodec(Note.serializer())

private val numbered: Correlation<Note, Note> = Correlation(
    sent = { note ->
        check(note.text != FAILING) { "no id" }
        ID
    },
    received = { note ->
        check(note.text != FAILING) { "no id" }
        note.text.substringBefore(':')
    },
)

private fun sessionOf(session: FakeSession, limits: ChannelLimits = ChannelLimits.Default): TypedSession<Note, Note> =
    TypedSession(
        session = session,
        request = requestOf(),
        protocol = null,
        endpoint = ChannelEndpoint(
            name = "room",
            path = "/room",
            receive = notes,
            send = notes,
            limits = limits,
            correlation = numbered,
        ) { },
        codecs = Codecs.Default,
    )

private fun FakeSession.arrive(text: String) {
    inbound.trySend(Frame.Text("""{"text":"$text"}"""))
}

class ChannelSessionEdgeTest : FunSpec({
    coroutineTestScope = true

    test("a request that may not wait at all has timed out, and the message that is there stays") {
        val session = FakeSession()
        val typed = sessionOf(session)
        session.arrive(REPLY)

        typed.request(Note("ask"), Duration.ZERO) shouldBe ChannelReply.TimedOut
        typed.receive() shouldBe Note(REPLY)
    }

    test("a correlation that fails for the request refuses it, and one that fails for a message keeps the message") {
        val session = FakeSession()
        val typed = sessionOf(session)
        listOf(FAILING, REPLY).forEach(session::arrive)

        typed.request(Note(FAILING), waiting) shouldBe ChannelReply.Refused
        typed.request(Note("ask"), waiting) shouldBe ChannelReply.Received(Note(REPLY))
        typed.receive() shouldBe Note(FAILING)
    }

    test("a message longer than the limit ends the channel instead of reaching the handler") {
        val session = FakeSession()
        val typed = sessionOf(session, channelLimits { maxMessageBytes = LIMIT })
        listOf("short", "x".repeat(LIMIT)).forEach(session::arrive)

        typed.receive() shouldBe Note("short")
        typed.receive() shouldBe null
        typed.closeCode shouldBe ChannelSession.TOO_BIG.toInt()
    }

    test("the end of a session is noticed when nothing can be written to it any more") {
        val broken = sessionOf(FakeSession { throw IOException("reset") })

        broken.awaitEnd()

        broken.isCut shouldBe false
    }
})
