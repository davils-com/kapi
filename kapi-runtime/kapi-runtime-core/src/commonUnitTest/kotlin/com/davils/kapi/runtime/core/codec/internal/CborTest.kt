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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.codec.codecs
import com.davils.kapi.runtime.core.codec.fixture.Pet
import com.davils.kapi.runtime.core.codec.internal.fixture.floatVectors
import com.davils.kapi.runtime.core.codec.internal.fixture.onWorker
import com.davils.kapi.runtime.core.codec.internal.fixture.readJson
import com.davils.kapi.runtime.core.codec.internal.fixture.readVectors
import com.davils.kapi.runtime.core.codec.internal.fixture.reasonOf
import com.davils.kapi.runtime.core.codec.internal.fixture.refusedVectors
import com.davils.kapi.runtime.core.codec.internal.fixture.treeLimits
import com.davils.kapi.runtime.core.codec.internal.fixture.writeVectors
import com.davils.kapi.runtime.core.codec.internal.fixture.written
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.double

private const val CBOR: String = "application/cbor"

private const val HUGE: Double = 1e30

private const val DEEP: Int = 300

private val rex: Pet = Pet("Rex")

private const val CHUNKS: Int = 10

class CborTest : FunSpec({
    context("the reader") {
        readVectors.forEach { [hex, json] ->
            test("reads $hex as $json") {
                readJson(hex) shouldBe Json.parseToJsonElement(json)
            }
        }

        floatVectors.forEach { [hex, number] ->
            test("reads $hex as the number $number") {
                readJson(hex).shouldBeInstanceOf<JsonPrimitive>().double shouldBe number
            }
        }

        refusedVectors.forEach { [hex, reason] ->
            test("refuses '$hex' because it $reason") {
                reasonOf(hex).shouldNotBeNull() shouldContain reason
            }
        }

        test("refuses what nests deeper than it follows") {
            reasonOf("81".repeat(DEEP) + "00").shouldNotBeNull() shouldContain "nests deeper"
            reasonOf("c0".repeat(DEEP) + "00").shouldNotBeNull() shouldContain "nests deeper"
        }

        test("reads arrays, maps and tags at the hard depth within the stack of a worker thread") {
            val nested = listOf("81", "a16161", "c0").map { prefix ->
                (prefix.repeat(Codecs.HARD_DEPTH) + "00").hexToByteArray()
            }
            val deeper = ("81".repeat(Codecs.HARD_DEPTH + 1) + "00").hexToByteArray()
            onWorker {
                nested.forEach { bytes ->
                    val read = CborReader(bytes, treeLimits.copy(maxDepth = Codecs.HARD_DEPTH)).read()
                    read.shouldBeInstanceOf<Decoding.Decoded<JsonElement>>()
                }
                val refused = CborReader(deeper, treeLimits.copy(maxDepth = Codecs.HARD_DEPTH)).read()
                refused.shouldBeInstanceOf<Decoding.Failed>()
            }
        }

        test("keeps the first reason when more than one thing is wrong") {
            reasonOf("821c1bffffffffffffffff").shouldNotBeNull() shouldContain "argument 28"
        }
    }

    context("the writer") {
        writeVectors.forEach { [json, hex] ->
            test("writes $json as $hex") {
                written(json) shouldBe hex
            }
        }

        test("writes a list of 25 items with a length of one byte") {
            val items = List(CborFormat.DIRECT + 1) { 0 }

            written(items.toString()) shouldBe "9819" + "00".repeat(items.size)
        }

        test("writes a literal that is no number it can keep as text") {
            val huge = CborWriter().write(JsonUnquotedLiteral("1e999"))
            val word = CborWriter().write(JsonUnquotedLiteral("abc"))

            huge.toByteArray().toHexString() shouldBe "653165393939"
            word.toByteArray().toHexString() shouldBe "63616263"
        }
    }

    context("an integer beyond 64 bits") {
        test("is refused by the writer instead of rounded, but a number that came from a Double is kept") {
            listOf("18446744073709551616", "-9223372036854775809").forEach { whole ->
                shouldThrow<SerializationException> { CborWriter().write(JsonUnquotedLiteral(whole)) }
            }
            readJson(written(JsonPrimitive(HUGE).toString())).shouldBeInstanceOf<JsonPrimitive>().double shouldBe HUGE
        }

        test("is refused when it is read into an unsigned type") {
            val codec = Codecs.Default.codecFor(CBOR).shouldNotBeNull()
            val read = listOf("1bffffffffffffffff", "20").map { hex ->
                codec.decode(ULong.serializer(), ByteString(hex.hexToByteArray()))
            }

            read.first() shouldBe Decoding.Decoded(ULong.MAX_VALUE)
            read.last().shouldBeInstanceOf<Decoding.Failed>()
        }
    }

    context("the codec") {
        test("reads and writes CBOR and what is structured as CBOR") {
            val codecs = Codecs.Default

            codecs.supports(CBOR) shouldBe true
            codecs.supports("application/senml+cbor") shouldBe true
        }

        test("writes a value as the CBOR of its JSON and reads it back") {
            val codec = Codecs.Default.codecFor(CBOR).shouldNotBeNull()
            val content = codec.encode(Pet.serializer(), rex)

            content.toByteArray().toHexString() shouldBe "a1646e616d6563526578"
            codec.decode(Pet.serializer(), content) shouldBe Decoding.Decoded(rex)
        }

        test("fails with the reason of the reader when the content is no CBOR") {
            val codec = Codecs.Default.codecFor(CBOR).shouldNotBeNull()
            val decoding = codec.decode(Pet.serializer(), ByteString("18".hexToByteArray()))

            decoding.shouldBeInstanceOf<Decoding.Failed>().reason shouldContain "ends early"
        }

        test("fails when the content has another shape than expected") {
            val codec = Codecs.Default.codecFor(CBOR).shouldNotBeNull()
            val decoding = codec.decode(Pet.serializer(), ByteString("83010203".hexToByteArray()))

            decoding.shouldBeInstanceOf<Decoding.Failed>()
        }

        test("keeps the depth the codecs are configured with") {
            val shallow = codecs { maxDepth = 2 }
            val codec = shallow.codecFor(CBOR).shouldNotBeNull()
            val decoding = codec.decode(Pet.serializer(), ByteString("81818100".hexToByteArray()))

            decoding.shouldBeInstanceOf<Decoding.Failed>().reason shouldContain "deeper than 2"
        }
    }

    test("the empty chunks of a string count as values") {
        val few = treeLimits.copy(maxNodes = CHUNKS)
        val texts = listOf(CHUNKS - 1, CHUNKS).map { chunks -> "7f" + "60".repeat(chunks) + "ff" }

        val [read, refused] = texts.map { text -> CborReader(text.hexToByteArray(), few).read() }

        read.shouldBeInstanceOf<Decoding.Decoded<*>>()
        refused.shouldBeInstanceOf<Decoding.Failed>().reason shouldBe "The content holds more than $CHUNKS values"
    }
})
