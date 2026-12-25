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
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.ServerLimits
import com.davils.kapi.runtime.server.fixture.CUT_PART
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.answerToCut
import com.davils.kapi.runtime.server.fixture.bodyReaders
import com.davils.kapi.runtime.server.fixture.cutRequest
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.internal.BodyCoding
import com.davils.kapi.runtime.server.internal.BodyRead
import com.davils.kapi.runtime.server.internal.BodySource
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.reply
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import kotlinx.io.IOException
import kotlinx.io.bytestring.ByteString

private const val DECLARED: Long = 100L

private const val LIMIT: Long = 1_000L

private suspend fun broken(content: ByteArray): ByteReadChannel {
    val channel = ByteChannel()
    channel.writeFully(content)
    channel.flush()
    channel.cancel(IOException("reset"))
    return channel
}

private fun sourceOf(
    declaredLength: Long?,
    coding: BodyCoding = BodyCoding.of(""),
    open: suspend () -> ByteReadChannel,
): BodySource = BodySource(
    open = open,
    declaredLength = declaredLength,
    isPresent = true,
    coding = coding,
    limits = ServerLimits.Default,
)

private fun codeOf(read: BodyRead<*>): String = read.shouldBeInstanceOf<BodyRead.Refused>().refusal.code

class TruncatedBodyTest : FunSpec({
    context("a body that ends before its declared length") {
        test("never reaches the handler as a whole, however the handler reads it") {
            bodyReaders.forEach { [type, part, read] ->
                val completed = mutableListOf<Any?>()
                val operation = Operation(name = "probe", method = "POST", path = PROBE) { request ->
                    val input = request.input()
                    val value = read(input)
                    if (input.isValid) completed += value
                    input.refused().takeUnless { input.isValid } ?: reply(HttpStatus.OK)
                }

                onCio(routes = { operation(operation) }) { port ->
                    answerToCut(port, cutRequest(type, part)) shouldContain ServerCodes.INCOMPLETE
                }

                completed.shouldBeEmpty()
            }
        }

        test("is refused as incomplete, whole or in pieces, and compressed") {
            val content = CUT_PART.encodeToByteArray()
            val coded = ContentCoding.Gzip.encoded(ByteString(content)).toByteArray()
            val gzip = BodyCoding.of("gzip")

            codeOf(sourceOf(DECLARED) { ByteReadChannel(content) }.bytes(LIMIT)) shouldBe ServerCodes.INCOMPLETE
            codeOf(sourceOf(DECLARED) { ByteReadChannel(content) }.stream(LIMIT) { }) shouldBe ServerCodes.INCOMPLETE
            codeOf(sourceOf(LIMIT, gzip) { ByteReadChannel(coded) }.bytes(LIMIT)) shouldBe ServerCodes.INCOMPLETE
            codeOf(sourceOf(LIMIT, gzip) { ByteReadChannel(coded) }.stream(LIMIT) { }) shouldBe ServerCodes.INCOMPLETE
        }
    }

    context("a body without a length") {
        test("is refused as incomplete when the engine reports that the connection broke") {
            val content = CUT_PART.encodeToByteArray()

            codeOf(sourceOf(null) { broken(content) }.bytes(LIMIT)) shouldBe ServerCodes.INCOMPLETE
            codeOf(sourceOf(null) { broken(content) }.stream(LIMIT) { }) shouldBe ServerCodes.INCOMPLETE
        }

        test("throws out of a streamed upload that broke") {
            val source = sourceOf(null) { broken(CUT_PART.encodeToByteArray()) }
            val upload = Upload(contentType = MediaType.OctetStream, length = null, source = source, limit = LIMIT)

            val failure = shouldThrow<BodyRefusedException> { upload.read { } }

            failure.status shouldBe HttpStatus.BAD_REQUEST
            failure.code shouldBe ServerCodes.INCOMPLETE
        }

        test("is whole when the channel ends without a failure") {
            val content = CUT_PART.encodeToByteArray()
            val read = sourceOf(null) { ByteReadChannel(content) }.bytes(LIMIT)

            read shouldBe BodyRead.Read(ByteString(content))
        }
    }
})
