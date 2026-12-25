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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.encoded
import com.davils.kapi.runtime.server.ServerLimits
import com.davils.kapi.runtime.server.ServerLimitsBuilder
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.close
import io.ktor.utils.io.writeFully
import kotlinx.io.IOException
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val ENOUGH: Long = 100L

private val content: ByteString = "abc".encodeToByteString()

private val coded: ByteString = ContentCoding.Gzip.encoded(content)

private val tooLarge: BodyRead<Long> = BodyRead.Refused(BodyRefusal.TooLarge)

private val incomplete: BodyRead<Long> = BodyRead.Refused(BodyRefusal.Incomplete)

private fun limitsOf(most: Long): ServerLimits {
    val builder = ServerLimitsBuilder()
    builder.maxRequestBytes = most
    return builder.build()
}

private fun sourceOf(
    coding: BodyCoding,
    declared: Long? = null,
    most: Long = ENOUGH,
    open: () -> ByteReadChannel,
): BodySource = BodySource(
    open = open,
    declaredLength = declared,
    isPresent = true,
    coding = coding,
    limits = limitsOf(most),
)

private suspend fun broken(sent: ByteString): ByteReadChannel {
    val channel = ByteChannel()
    channel.writeFully(sent.toByteArray())
    channel.flush()
    channel.close(IOException("reset"))
    return channel
}

class BodySourceTest : FunSpec({
    val gzip = BodyCoding.Coded(ContentCoding.Gzip)

    context("a compressed body that streams") {
        test("is read when both its sizes are within their limits") {
            val source = sourceOf(gzip, declared = coded.size.toLong()) { ByteReadChannel(coded.toByteArray()) }
            val pieces = mutableListOf<ByteString>()
            val size = content.size.toLong()

            source.stream(size) { piece -> pieces += piece } shouldBe BodyRead.Read(size)
            pieces shouldBe listOf(content)
        }

        test("is refused by its declared length before a byte of it is read") {
            val opened = mutableListOf<ByteString>()
            val source = sourceOf(gzip, declared = ENOUGH + 1) {
                opened += coded
                ByteReadChannel(coded.toByteArray())
            }

            source.stream(ENOUGH) { } shouldBe tooLarge
            opened shouldBe emptyList()
        }

        test("is refused when more arrives than the server reads, although no length was declared") {
            val source = sourceOf(gzip, most = coded.size - 1L) { ByteReadChannel(coded.toByteArray()) }

            source.stream(ENOUGH) { } shouldBe tooLarge
        }

        test("is refused when a single byte is more than its limit") {
            val single = ContentCoding.Gzip.encoded("a".encodeToByteString())
            val source = sourceOf(gzip) { ByteReadChannel(single.toByteArray()) }

            source.stream(limit = 0L) { } shouldBe tooLarge
        }

        test("is incomplete when fewer bytes arrive than it declared or its connection breaks") {
            val part = ByteString(coded.toByteArray().copyOf(coded.size / 2))
            val short = sourceOf(gzip, declared = coded.size.toLong()) { ByteReadChannel(part.toByteArray()) }
            val channel = broken(part)

            short.stream(ENOUGH) { } shouldBe incomplete
            sourceOf(gzip) { channel }.stream(ENOUGH) { } shouldBe incomplete
        }

        test("in a coding the server does not inflate is refused as such") {
            val source = sourceOf(BodyCoding.Unsupported) { ByteReadChannel(coded.toByteArray()) }

            source.stream(ENOUGH) { } shouldBe BodyRead.Refused(BodyRefusal.UnsupportedEncoding)
        }
    }

    test("a body without a declared length is incomplete when its connection breaks") {
        val channel = broken(content)

        sourceOf(BodyCoding.Identity) { channel }.stream(ENOUGH) { } shouldBe incomplete
        sourceOf(BodyCoding.Identity) { ByteReadChannel(content.toByteArray()) }.stream(ENOUGH) { } shouldBe
            BodyRead.Read(content.size.toLong())
    }
})
