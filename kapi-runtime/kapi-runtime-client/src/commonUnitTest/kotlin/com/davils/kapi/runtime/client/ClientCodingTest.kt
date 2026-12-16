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
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.stream.StreamEvent
import com.davils.kapi.runtime.client.stream.bytes
import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.decoded
import com.davils.kapi.runtime.core.coding.encoded
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val NOTE: String = """{"text":"a note, a note, a note"}"""

private const val SMALL: Long = 64L

private const val BROTLI: String = "br"

private const val CORRUPT: String = "Corrupt"

private const val IDENTITY: String = "identity"

private const val NOTES: String = "/notes"

private const val BOMB: Int = 1_000_000

private val note: ByteString = NOTE.encodeToByteString()

private fun MockRequestHandleScope.coded(coding: ContentCoding, content: ByteString): HttpResponseData = respond(
    content = coding.encoded(content).toByteArray(),
    status = HttpStatusCode.OK,
    headers = headersOf(name = HttpHeaders.ContentEncoding, value = coding.token),
)

private fun contentOf(exchange: Exchange): ByteString? = (exchange as? Exchange.Answered)?.content

private val posted = apiCall(operation = "addNote", method = "POST") {
    path(NOTES)
    body(MediaType.Json, note)
}

class ClientCodingTest : FunSpec({
    test("asks for the codings it accepts and decodes an answer in each of them") {
        ContentCoding.entries.forEach { coding ->
            val exchanges = Exchanges(configure = { contentCodings = ContentCoding.entries }) { coded(coding, note) }

            contentOf(exchanges.execute(pets)) shouldBe note
            exchanges.requests.single().headers[HttpHeaders.AcceptEncoding] shouldBe "gzip, deflate, br"
        }
    }

    test("leaves an answer in a coding it does not accept as it is and asks for none by default") {
        val coded = ContentCoding.Brotli.encoded(note)
        val exchanges = Exchanges(configure = { contentCodings = listOf(ContentCoding.Gzip) }) {
            coded(ContentCoding.Brotli, note)
        }
        val plain = Exchanges()
        val unknown = Exchanges(configure = { contentCodings = listOf(ContentCoding.Gzip) }) {
            respond(content = NOTE, headers = headersOf(name = HttpHeaders.ContentEncoding, value = "compress"))
        }

        contentOf(unknown.execute(pets)) shouldBe note
        contentOf(exchanges.execute(pets)) shouldBe coded
        contentOf(plain.execute(pets)).shouldBeInstanceOf<ByteString>()
        val request = plain.requests.single()
        request.headers[HttpHeaders.AcceptEncoding].shouldBeNull()
    }

    test("ends a call whose answer decodes beyond the limit as too large, and a corrupt one as an encoding failure") {
        val bomb = Exchanges(configure = {
            contentCodings = listOf(ContentCoding.Gzip)
            maxResponseBytes = SMALL
        }) { coded(ContentCoding.Gzip, ByteString(ByteArray(BOMB))) }
        val corrupt = Exchanges(configure = { contentCodings = listOf(ContentCoding.Gzip) }) {
            respond(content = NOTE, headers = headersOf(name = HttpHeaders.ContentEncoding, value = "gzip"))
        }

        bomb.execute(pets) shouldBe Exchange.Failed(CallFailure.TooLarge(SMALL))
        val failure = corrupt.execute(pets).shouldBeInstanceOf<Exchange.Failed>().failure
        failure.shouldBeInstanceOf<CallFailure.Encoding>().coding shouldBe "gzip"
    }

    test("writes the bodies of its calls in its request coding") {
        val exchanges = Exchanges(configure = { requestCoding = ContentCoding.Brotli })

        exchanges.execute(posted)
        val request = exchanges.requests.single()

        request.headers[HttpHeaders.ContentEncoding] shouldBe "br"
        ContentCoding.Brotli.decoded(ByteString(request.body.toByteArray()), SMALL) shouldBe Outcome.Success(note)
    }

    test("keeps the Accept-Encoding a call names and never codes an upload that streams") {
        val exchanges = Exchanges(configure = {
            contentCodings = listOf(ContentCoding.Gzip)
            requestCoding = ContentCoding.Gzip
        })
        val own = apiCall(operation = "listNotes", method = "GET") {
            path(NOTES)
            header(name = HttpHeaders.AcceptEncoding, value = IDENTITY)
        }
        val streamed = apiCall(operation = "putNote", method = "PUT") {
            path(NOTES)
            upload(MediaType.OctetStream, flowOf(note))
        }

        exchanges.execute(own)
        exchanges.execute(streamed)
        val [first, second] = exchanges.requests

        first.headers.getAll(HttpHeaders.AcceptEncoding) shouldBe listOf(IDENTITY)
        second.headers[HttpHeaders.ContentEncoding].shouldBeNull()
    }

    test("decodes a stream as it arrives") {
        val exchanges = Exchanges(configure = { contentCodings = listOf(ContentCoding.Deflate) }) {
            coded(ContentCoding.Deflate, note)
        }

        val events = exchanges.withClient { client -> client.bytes(pets).toList() }

        val chunks = events.filterIsInstance<StreamEvent.Item<ByteString>>()
        chunks.joinToString("") { item -> item.value.toByteArray().decodeToString() } shouldBe NOTE
    }

    test("shows an encoding failure by its coding and reason, and is equal by them") {
        val failure = CallFailure.Encoding(coding = BROTLI, reason = CORRUPT)
        val same = CallFailure.Encoding(coding = BROTLI, reason = CORRUPT)

        failure shouldBe same
        failure.hashCode() shouldBe same.hashCode()
        failure.toString() shouldBe "Encoding(br, Corrupt)"
    }
})
