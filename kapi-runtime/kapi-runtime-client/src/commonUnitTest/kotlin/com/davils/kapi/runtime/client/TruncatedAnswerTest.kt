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

package com.davils.kapi.runtime.client

import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.Note
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.internal.isWireLengthKnown
import com.davils.kapi.runtime.client.oauth.fixture.TokenServer
import com.davils.kapi.runtime.client.stream.StreamEvent
import com.davils.kapi.runtime.client.stream.bytes
import com.davils.kapi.runtime.client.stream.events
import com.davils.kapi.runtime.client.stream.lines
import com.davils.kapi.runtime.client.stream.records
import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.encoded
import com.davils.kapi.runtime.core.negotiation.MediaType
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.io.IOException
import kotlinx.io.bytestring.encodeToByteString

private const val LINE_FEED: String = "\n"

private const val PART: String = """{"text":"a"}""" + LINE_FEED + """{"text":"b"}"""

private val twoEvents: String = listOf("data: a", "", "data: b", "").joinToString(LINE_FEED)

private const val MISSING: Int = 50

private const val TOKEN: String = """{"access_token":"t1","token_type":"Bearer"}"""

private val streams: List<(ApiClient) -> Flow<StreamEvent<*>>> = listOf(
    { client -> client.lines(pets) },
    { client -> client.records(Note.serializer(), pets) },
)

private suspend fun broken(content: ByteArray): ByteReadChannel {
    val channel = ByteChannel()
    channel.writeFully(content)
    channel.flush()
    channel.cancel(IOException("reset"))
    return channel
}

private fun MockRequestHandleScope.cut(
    content: ByteArray,
    type: String = "application/json",
    more: Headers = Headers.Empty,
): HttpResponseData = respond(
    content = ByteReadChannel(content),
    status = HttpStatusCode.OK,
    headers = Headers.build {
        append(name = HttpHeaders.ContentType, value = type)
        append(name = HttpHeaders.ContentLength, value = (content.size + MISSING).toString())
        appendAll(more)
    },
)

private fun failureOf(exchange: Exchange): CallFailure = exchange.shouldBeInstanceOf<Exchange.Failed>().failure

private fun failureOf(events: List<StreamEvent<*>>): CallFailure =
    failureOf(events.last().shouldBeInstanceOf<StreamEvent.Ended>().exchange)

class TruncatedAnswerTest : FunSpec({
    context("an answer that ends before its declared length") {
        test("fails the call instead of answering with the part that arrived").config(enabled = isWireLengthKnown()) {
            val exchanges = Exchanges { cut(PART.encodeToByteArray()) }

            failureOf(exchanges.execute(pets)).shouldBeInstanceOf<CallFailure.Unreachable>()
        }

        test("fails a stream of bytes after what arrived").config(enabled = isWireLengthKnown()) {
            val exchanges = Exchanges { cut(PART.encodeToByteArray()) }
            val events = exchanges.withClient { client -> client.bytes(pets).toList() }

            events shouldHaveSize 2
            failureOf(events).shouldBeInstanceOf<CallFailure.Unreachable>()
        }

        test("never hands out the cut last item of a stream").config(enabled = isWireLengthKnown()) {
            streams.forEach { stream ->
                val exchanges = Exchanges { cut(PART.encodeToByteArray()) }
                val events = exchanges.withClient { client -> stream(client).toList() }

                events shouldHaveSize 2
                failureOf(events).shouldBeInstanceOf<CallFailure.Unreachable>()
            }
        }

        test("fails a stream of events after the whole ones").config(enabled = isWireLengthKnown()) {
            val exchanges = Exchanges { cut(twoEvents.encodeToByteArray(), type = "text/event-stream") }
            val events = exchanges.withClient { client -> client.events(pets).toList() }

            events shouldHaveSize 2
            failureOf(events).shouldBeInstanceOf<CallFailure.Unreachable>()
        }

        test("is measured before it is decoded").config(enabled = isWireLengthKnown()) {
            val coding = ContentCoding.Gzip
            val content = coding.encoded("a".repeat(MISSING * MISSING).encodeToByteString()).toByteArray()
            val coded = headersOf(name = HttpHeaders.ContentEncoding, value = coding.token)
            val exchanges = Exchanges(configure = { contentCodings = listOf(coding) }) { cut(content, more = coded) }

            failureOf(exchanges.execute(pets)).shouldBeInstanceOf<CallFailure.Unreachable>()
            val events = exchanges.withClient { client -> client.bytes(pets).toList() }
            failureOf(events).shouldBeInstanceOf<CallFailure.Unreachable>()
        }

        test("gives no token").config(enabled = isWireLengthKnown()) {
            val server = TokenServer { cut(TOKEN.encodeToByteArray()) }

            shouldThrowAny { server.withTokens { tokens -> tokens.token() } }
        }
    }

    context("an answer whose connection breaks") {
        test("fails the call and the stream without a declared length") {
            val exchanges = Exchanges { respond(broken(PART.encodeToByteArray())) }

            failureOf(exchanges.execute(pets)).shouldBeInstanceOf<CallFailure.Unreachable>()
            val events = exchanges.withClient { client -> client.lines(pets).toList() }
            failureOf(events).shouldBeInstanceOf<CallFailure.Unreachable>()
        }
    }

    context("an answer that has no body by its nature") {
        test("is whole whatever length it declares") {
            val head = apiCall(operation = "headPets", method = "HEAD") { path("/pets") }
            val length = headersOf(name = HttpHeaders.ContentLength, value = MISSING.toString())
            val present = Exchanges { respond(content = "", headers = length) }
            val unchanged = Exchanges {
                respond(content = "", status = HttpStatusCode.NotModified, headers = length)
            }

            present.execute(head).shouldBeInstanceOf<Exchange.Answered>()
            unchanged.execute(pets).shouldBeInstanceOf<Exchange.Answered>()
        }

        test("is whole when a coded answer declares its coded length") {
            val coding = ContentCoding.Gzip
            val content = coding.encoded(PART.encodeToByteString()).toByteArray()
            val headers = Headers.build {
                append(name = HttpHeaders.ContentEncoding, value = coding.token)
                append(name = HttpHeaders.ContentLength, value = content.size.toString())
            }
            val exchanges = Exchanges(configure = { contentCodings = listOf(coding) }) {
                respond(content = content, headers = headers)
            }
            val events = exchanges.withClient { client -> client.lines(pets).toList() }

            exchanges.execute(pets).shouldBeInstanceOf<Exchange.Answered>()
            val ended = events.last().shouldBeInstanceOf<StreamEvent.Ended>()
            ended.exchange.shouldBeInstanceOf<Exchange.Answered>()
        }
    }

    context("an upload whose source breaks") {
        test("fails the call instead of ending its content early") {
            val exchanges = Exchanges { request ->
                val body = request.body.shouldBeInstanceOf<OutgoingContent.WriteChannelContent>()
                body.writeTo(ByteChannel())
                respond("stored")
            }
            val source = broken(PART.encodeToByteArray())
            val call = apiCall(operation = "putPet", method = "PUT") {
                path("/pets")
                upload(MediaType.OctetStream, source)
            }

            failureOf(exchanges.execute(call)).shouldBeInstanceOf<CallFailure.Unreachable>()
        }
    }
})
