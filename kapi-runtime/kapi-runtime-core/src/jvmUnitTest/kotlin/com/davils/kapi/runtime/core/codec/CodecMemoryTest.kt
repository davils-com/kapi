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

package com.davils.kapi.runtime.core.codec

import com.sun.management.ThreadMXBean
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonElement
import java.lang.management.ManagementFactory
import java.nio.ByteBuffer

private const val TEXT: String = "text/plain"

private const val VALUES: Int = 100_000

private const val WIDE_ARRAY: Int = 0x9A

private const val MOST_COPIES: Long = 8L

private val codecs: Codecs = codecs { maxNodes = 1_000 }

private val refused: Decoding<Nothing> = Decoding.Failed("The content holds more than 1000 values")

private fun allocatedBy(content: ByteString, type: String): Long {
    val threads = ManagementFactory.getThreadMXBean().shouldBeInstanceOf<ThreadMXBean>()
    val expected = refused.takeUnless { type == TEXT } ?: codecs.decode(JsonElement.serializer(), content, TEXT)
    codecs.decode(JsonElement.serializer(), content, type) shouldBe expected
    val before = threads.currentThreadAllocatedBytes
    val decoding = codecs.decode(JsonElement.serializer(), content, type)
    val allocated = threads.currentThreadAllocatedBytes - before
    decoding shouldBe expected
    return allocated
}

private fun cborOf(count: Int): ByteString {
    val content = ByteBuffer.allocate(1 + Int.SIZE_BYTES + count)
    val written = content.put(WIDE_ARRAY.toByte()).putInt(count)
    return ByteString(written.array())
}

class CodecMemoryTest : FunSpec({
    test("many small values take no more memory as JSON or CBOR than as text") {
        val text = List(VALUES) { 0 }.toString()
        val json = text.encodeToByteString()
        val most = json.size * MOST_COPIES

        allocatedBy(json, TEXT) shouldBeLessThan most
        allocatedBy(json, "application/json") shouldBeLessThan most
        allocatedBy(cborOf(VALUES), "application/cbor") shouldBeLessThan most
    }
})
