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

package com.davils.kapi.runtime.server.request

import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.encoded
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.fixture.JSON
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.probe
import com.davils.kapi.runtime.server.fixture.probing
import com.davils.kapi.runtime.server.fixture.problemOf
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.io.bytestring.ByteString

private const val OCTETS: String = "application/octet-stream"

private const val GZIP: String = "gzip"

private const val OK: Int = 200

private const val BAD_REQUEST: Int = 400

private const val TOO_LARGE: Int = 413

private const val UNSUPPORTED: Int = 415

private const val SMALL: Long = 8L

private const val BOMB: Int = 100_000

private const val PIECE: Int = 65_536

private const val MOST_CODED: Long = 4_096L

private const val NOISE: Int = 251

private const val TRUNCATED: Int = 4

private const val NOTE: String = """{"text":"a"}"""

private const val CONTENT_TYPE: String = "Content-Type"

private const val CONTENT_ENCODING: String = "Content-Encoding"

private fun coded(coding: ContentCoding, content: ByteArray): ByteArray {
    val encoded = coding.encoded(ByteString(content))
    return encoded.toByteArray()
}

private fun gzipped(content: ByteArray): ByteArray = coded(ContentCoding.Gzip, content)

private fun truncated(content: ByteArray): ByteArray = content.copyOf(content.size - TRUNCATED)

private suspend fun ApplicationTestBuilder.send(
    body: ByteArray,
    type: String? = JSON,
    encoding: String? = null,
): HttpResponse = client.post(PROBE) {
    type?.let { value -> header(CONTENT_TYPE, value) }
    encoding?.let { value -> header(CONTENT_ENCODING, value) }
    setBody(body)
}

private fun bodyProbe(): Operation = probe { input ->
    input.body(deserializer = Note.serializer(), isRequired = true, mediaTypes = listOf(MediaRange.Any))
}

private suspend fun streamedOf(input: Input): List<Any> {
    val upload = input.upload(isRequired = true, mediaTypes = listOf(MediaRange.of("application/*")))
    var total = 0L
    upload?.read { chunk -> total += chunk.size }
    return listOf(upload?.run { contentType.toString() }.orEmpty(), total)
}

private suspend fun piecesOf(input: Input): List<Any> {
    val pieces = mutableListOf(0)
    input.upload(isRequired = true)?.read { piece -> pieces += piece.size }
    return listOf(pieces.sum(), pieces.max() <= PIECE)
}

private suspend fun failing(input: Input): String {
    val failure = CompressionException(CompressionFailure.Corrupt, "a file of the handler")
    val caught = shouldThrow<CompressionException> { input.upload(isRequired = true)?.read { throw failure } }
    return (caught === failure).toString()
}

class CompressedBodyTest : FunSpec({
    context("a compressed body") {
        test("is inflated from gzip, deflate and br before it is read, on every target") {
            probing(bodyProbe()) {
                ContentCoding.entries.forEach { coding ->
                    val body = coded(coding, NOTE.encodeToByteArray())

                    send(body, encoding = coding.token).bodyAsText() shouldBe Note("a").toString()
                }
                send(NOTE.encodeToByteArray(), encoding = "identity").bodyAsText() shouldBe Note("a").toString()
            }
        }

        test("has no length as an upload, since the declared one counts the compressed bytes") {
            probing(probe { input -> input.upload(isRequired = true)?.length }) {
                val content = NOTE.encodeToByteArray()

                send(content).bodyAsText() shouldBe content.size.toString()
                send(gzipped(content), encoding = "gzip").bodyAsText() shouldBe "null"
            }
        }

        test("is refused as malformed when it is cut short in any coding") {
            probing(bodyProbe()) {
                ContentCoding.entries.forEach { coding ->
                    val body = coded(coding, NOTE.encodeToByteArray())

                    send(truncated(body), encoding = coding.token).status.value shouldBe BAD_REQUEST
                }
            }
        }

        test("is refused with the codings the server inflates when its coding is unknown or stacked") {
            probing(bodyProbe()) {
                val unknown = send(NOTE.encodeToByteArray(), encoding = "compress")
                val stacked = client.post(PROBE) {
                    header(key = CONTENT_TYPE, value = JSON)
                    header(key = CONTENT_ENCODING, value = "gzip")
                    header(key = CONTENT_ENCODING, value = "gzip")
                    setBody(gzipped(gzipped(NOTE.encodeToByteArray())))
                }

                unknown.status.value shouldBe UNSUPPORTED
                unknown.headers["Accept-Encoding"] shouldBe "gzip, deflate, br"
                problemOf(unknown).code shouldBe ServerCodes.UNSUPPORTED_ENCODING
                stacked.status.value shouldBe UNSUPPORTED
            }
        }

        test("is refused with 413 when it inflates beyond the limit, however small it is compressed, in any coding") {
            probing(bodyProbe(), settings = { limits { maxDecompressedBytes = BOMB / 2L } }) {
                ContentCoding.entries.forEach { coding ->
                    val bomb = coded(coding, ByteArray(BOMB))

                    send(bomb, encoding = coding.token).status.value shouldBe TOO_LARGE
                }
            }
        }

        test("is refused as malformed when it is no such coding or its checksum does not match") {
            probing(bodyProbe()) {
                send(NOTE.encodeToByteArray(), encoding = GZIP).status.value shouldBe BAD_REQUEST
                send(NOTE.encodeToByteArray(), encoding = "deflate").status.value shouldBe BAD_REQUEST
                listOf(ContentCoding.Gzip, ContentCoding.Deflate).forEach { coding ->
                    val body = coded(coding, NOTE.encodeToByteArray())
                    val last = body.size - 1
                    body[last] = body[last].inc()

                    send(body, encoding = coding.token).status.value shouldBe BAD_REQUEST
                }
            }
        }

        test("is refused when it is larger than the server reads before it is inflated") {
            probing(bodyProbe(), settings = { limits { maxRequestBytes = SMALL } }) {
                send(gzipped(NOTE.encodeToByteArray()), encoding = GZIP).status.value shouldBe TOO_LARGE
            }
        }
    }

    context("a compressed upload that streams") {
        test("hands its inflated pieces to the handler as they arrive") {
            probing(probe { input -> streamedOf(input) }) {
                send(gzipped(ByteArray(BOMB)), type = OCTETS, encoding = GZIP).bodyAsText() shouldBe
                    "[application/octet-stream, $BOMB]"
            }
        }

        test("that inflates to nothing streams nothing") {
            probing(probe { input -> piecesOf(input) }) {
                send(gzipped(ByteArray(0)), type = OCTETS, encoding = GZIP).bodyAsText() shouldBe "[0, true]"
            }
        }

        test("is inflated piece by piece in every coding and never held as a whole") {
            probing(probe { input -> piecesOf(input) }) {
                ContentCoding.entries.forEach { coding ->
                    val body = coded(coding, ByteArray(BOMB))

                    send(body, type = OCTETS, encoding = coding.token).bodyAsText() shouldBe
                        "[$BOMB, true]"
                }
            }
        }

        test("is refused when it is too large before or after it is inflated, cut short or no such coding") {
            val limits: ServerSettingsBuilder.() -> Unit = {
                limits {
                    maxRequestBytes = MOST_CODED
                    maxDecompressedBytes = PIECE.toLong()
                }
            }
            probing(probe { input -> piecesOf(input) }, settings = limits) {
                val content = gzipped(ByteArray(PIECE))
                val noise = ByteArray(BOMB) { index -> (index * index % NOISE).toByte() }

                send(content, type = OCTETS, encoding = GZIP).status.value shouldBe OK
                send(gzipped(ByteArray(BOMB)), type = OCTETS, encoding = GZIP).status.value shouldBe TOO_LARGE
                send(noise, type = OCTETS, encoding = GZIP).status.value shouldBe TOO_LARGE
                send(truncated(content), type = OCTETS, encoding = GZIP).status.value shouldBe BAD_REQUEST
                send(NOTE.encodeToByteArray(), type = OCTETS, encoding = GZIP).status.value shouldBe BAD_REQUEST
                send(content, type = OCTETS, encoding = "compress").status.value shouldBe UNSUPPORTED
            }
        }

        test("passes a failure of the handler on, even one that looks like a broken body") {
            probing(probe { input -> failing(input) }) {
                send(gzipped(ByteArray(PIECE)), type = OCTETS, encoding = GZIP).bodyAsText() shouldBe "true"
            }
        }
    }
})
