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

package com.davils.kapi.runtime.core.coding

import com.davils.kompress.core.CompressionException
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readBuffer
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.io.IOException
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.io.readByteArray

private const val TEXT: String = """{"text":"a coded body, a coded body, a coded body"}"""

private const val BOMB: Int = 1_000_000

private const val LIMIT: Long = 1_000L

private const val CUT: Int = 3

private val plain: ByteString = TEXT.encodeToByteString()

private suspend fun ByteReadChannel.all(): ByteArray = readBuffer().use { buffer -> buffer.readByteArray() }

private suspend fun roundTripOf(coding: ContentCoding): ByteArray = coroutineScope {
    val encoder = CodingEncoder(coding)
    val coded = encoder.encode(ByteReadChannel(plain.toByteArray()), coroutineContext)
    val decoded = encoder.decode(ByteReadChannel(coded.all()), coroutineContext)
    decoded.all()
}

private suspend fun writtenThrough(coding: ContentCoding): ByteArray = coroutineScope {
    val encoder = CodingEncoder(coding)
    val channel = ByteChannel()
    val target: ByteWriteChannel = channel
    val coded: ByteReadChannel = channel
    val plainSide = encoder.encode(target, coroutineContext)
    launch {
        plainSide.writeFully(plain.toByteArray())
        plainSide.flushAndClose()
    }
    when (val decoded = coding.decoded(ByteString(coded.all()), LIMIT)) {
        is Outcome.Success -> decoded.value.toByteArray()
        is Outcome.Failure -> ByteArray(0)
    }
}

class ContentCodingTest : FunSpec({
    context("a content coding") {
        test("is found by its token without regard to case and blanks, and x-gzip is gzip") {
            ContentCoding.of(" GZIP ") shouldBe ContentCoding.Gzip
            ContentCoding.of("x-gzip") shouldBe ContentCoding.Gzip
            ContentCoding.of("deflate") shouldBe ContentCoding.Deflate
            ContentCoding.of("br") shouldBe ContentCoding.Brotli
            ContentCoding.of("identity").shouldBeNull()
            ContentCoding.of("gzip, br").shouldBeNull()
            ContentCoding.ACCEPTED shouldBe "gzip, deflate, br"
        }

        test("decodes what it encodes, in every coding") {
            ContentCoding.entries.forEach { coding ->
                val coded = coding.encoded(plain)

                coded shouldNotBe plain
                coding.decoded(coded, LIMIT) shouldBe Outcome.Success(plain)
            }
        }

        test("never codes the part of a source that broke as if it were whole") {
            ContentCoding.entries.forEach { coding ->
                val source = ByteChannel()
                source.writeFully(plain.toByteArray())
                source.flush()
                source.cancel(IOException("reset"))

                val broken: ByteReadChannel = source

                val encoder = CodingEncoder(coding)

                shouldThrowAny {
                    supervisorScope { encoder.encode(broken, coroutineContext).all() }
                }
            }
        }

        test("refuses a bomb beyond the limit, however small it is coded") {
            ContentCoding.entries.forEach { coding ->
                val bomb = coding.encoded(ByteString(ByteArray(BOMB)))

                coding.decoded(bomb, LIMIT) shouldBe Outcome.Failure(CompressionFailure.LimitExceeded)
            }
        }

        test("refuses content that is cut short or not what its coding says") {
            ContentCoding.entries.forEach { coding ->
                val coded = coding.encoded(plain)
                val cut = coded.substring(startIndex = 0, endIndex = coded.size - CUT)

                (coding.decoded(cut, LIMIT) is Outcome.Failure) shouldBe true
            }
            (ContentCoding.Gzip.decoded(plain, LIMIT) is Outcome.Failure) shouldBe true
            (ContentCoding.Deflate.decoded(plain, LIMIT) is Outcome.Failure) shouldBe true
        }

        test("refuses a limit that is not above zero") {
            shouldThrow<ValidationException> { ContentCoding.Gzip.decoded(plain, 0L) }
        }
    }

    context("the encoder of Ktor") {
        test("codes and decodes channels in every coding, both ways") {
            ContentCoding.entries.forEach { coding ->
                roundTripOf(coding) shouldBe plain.toByteArray()
                writtenThrough(coding) shouldBe plain.toByteArray()
            }
        }

        test("fails the decoded channel of a bomb instead of cutting it") {
            coroutineScope {
                val limits = DecompressionLimits(maximumOutputBytes = LIMIT)
                val encoder = CodingEncoder(coding = ContentCoding.Gzip, limits = limits)
                val bomb = ContentCoding.Gzip.encoded(ByteString(ByteArray(BOMB)))
                val decoded = encoder.decode(ByteReadChannel(bomb.toByteArray()), coroutineContext)

                val failure = shouldThrowAny { decoded.all() }

                val causes = generateSequence(failure) { cause -> cause.cause }
                causes.any { cause -> cause is CompressionException } shouldBe true
            }
        }

        test("is named after its coding, equal by its parts and shows them") {
            val encoder = CodingEncoder(ContentCoding.Brotli)

            encoder.name shouldBe "br"
            encoder shouldBe CodingEncoder(ContentCoding.Brotli)
            encoder.hashCode() shouldBe CodingEncoder(ContentCoding.Brotli).hashCode()
            encoder shouldNotBe CodingEncoder(ContentCoding.Gzip)
            encoder.toString() shouldContain "Brotli"
        }
    }
})
