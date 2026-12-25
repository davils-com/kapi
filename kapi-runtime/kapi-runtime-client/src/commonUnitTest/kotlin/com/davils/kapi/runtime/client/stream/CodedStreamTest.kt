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

package com.davils.kapi.runtime.client.stream

import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.Note
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.encoded
import com.davils.kapi.runtime.core.framing.FramingFailure
import com.davils.kapi.runtime.core.framing.framingLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.engine.mock.respond
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.launch
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val LIMIT: Int = 1_024

private const val DECODED: Int = 400_000

private const val EVENTS: Int = 3

private const val PLAIN: String = "identity"

private val endless: ByteString = ("data: " + "x".repeat(DECODED)).encodeToByteString()

private val quick: Reconnection = reconnection {
    maxReconnects = 1
    delay = 1.milliseconds
}

private val tooLong: CallFailure = CallFailure.Framing(FramingFailure.RecordTooLong)

private val streams: List<Pair<(ApiClient) -> Flow<StreamEvent<Any>>, CallFailure>> = listOf(
    Pair({ client -> client.lines(pets) }, CallFailure.TooLarge(LIMIT.toLong())),
    Pair({ client -> client.records(Note.serializer(), pets) }, tooLong),
    Pair({ client -> client.events(pets) }, tooLong),
    Pair({ client -> client.events(pets, quick) }, tooLong),
)

private fun streamHeaders(coding: ContentCoding?): Headers = Headers.build {
    append(name = HttpHeaders.ContentType, value = "text/event-stream")
    coding?.let { found -> append(name = HttpHeaders.ContentEncoding, value = found.token) }
}

private fun answering(coding: ContentCoding?, content: ByteString): Exchanges {
    val headers = streamHeaders(coding)
    return Exchanges(configure = {
        contentCodings = ContentCoding.entries
        framing = framingLimits {
            maxRecordBytes = LIMIT
            maxEventBytes = LIMIT
        }
    }) {
        respond(
            content = ByteReadChannel(content.toByteArray()),
            status = HttpStatusCode.OK,
            headers = headers,
        )
    }
}

private fun live(body: ByteReadChannel, coding: ContentCoding): Exchanges =
    Exchanges(configure = { contentCodings = listOf(coding) }) { request ->
        val asked = request.headers[HttpHeaders.AcceptEncoding].orEmpty()
        val headers = streamHeaders(coding.takeIf { found -> found.token in asked })
        respond(content = body, status = HttpStatusCode.OK, headers = headers)
    }

class CodedStreamTest : FunSpec({
    ContentCoding.entries.forEach { coding ->
        test("each event of a live stream arrives when it was sent, with $coding").config(timeout = 20.seconds) {
            val body = ByteChannel()
            val arrived = Channel<String>(Channel.UNLIMITED)
            val exchanges = live(body, coding)

            coroutineScope {
                val reading = launch {
                    exchanges.withClient { client ->
                        client.events(pets).collect { event -> arrived.send((event as StreamEvent.Item).value.data) }
                    }
                }
                repeat(EVENTS) { number ->
                    body.writeFully("data: $number\n\n".encodeToByteArray())
                    body.flush()
                    arrived.receive() shouldBe "$number"
                }
                reading.cancelAndJoin()
            }

            exchanges.requests.single().headers[HttpHeaders.AcceptEncoding] shouldBe "identity"
        }
    }

    listOf(null, ContentCoding.Gzip, ContentCoding.Deflate, ContentCoding.Brotli).forEach { coding ->
        val name = coding?.token ?: PLAIN
        test("a stream beyond its limit ends at once with its failure, coded as $name").config(timeout = 20.seconds) {
            val content = coding?.encoded(endless) ?: endless
            streams.forEach { [stream, failure] ->
                val exchanges = answering(coding, content)

                val last = exchanges.withClient { client -> stream(client).last() }

                last shouldBe StreamEvent.Ended(Exchange.Failed(failure))
                exchanges.requests.size shouldBe 1
            }
        }
    }
})
