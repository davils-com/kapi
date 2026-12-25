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

package com.davils.kapi.runtime.xml

import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.xml.fixture.CounterSerializer
import com.davils.kapi.runtime.xml.fixture.Gauge
import com.davils.kapi.runtime.xml.fixture.OptionalReadingSerializer
import com.davils.kapi.runtime.xml.fixture.Reading
import com.davils.kapi.runtime.xml.fixture.Shape
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.serializer

private const val AMOUNT: Double = -1_500.0

private const val RATIO: Float = 0.5f

private const val COUNT: Int = 7

private const val SIZE: UInt = 3_000_000_000u

private const val HALF: ULong = 9_223_372_036_854_775_808u

private val codec: XmlCodec = xmlCodec()

private val largest: Reading = Reading(
    serial = ULong.MAX_VALUE,
    serials = listOf(0u, Long.MAX_VALUE.toULong(), HALF),
    size = SIZE,
    port = UShort.MAX_VALUE,
    level = UByte.MAX_VALUE,
)

private val refused: List<String> = listOf("amount", "ratio", "parts").flatMap { name ->
    listOf("NaN", "Infinity", "-Infinity", "INF", "0x1p4", "10d", "1f", "1e999", "+-1", "+", "", "one").map { word ->
        "<$name>$word</$name>"
    }
} +
    listOf(
        "<ratio>1e39</ratio>",
        "<count>2147483648</count>",
        "<count>\u0667</count>",
        "<count>1.5</count>",
        "<tiny>128</tiny>",
        "<small>-32769</small>",
        "<whole>9223372036854775808</whole>",
        "<serial>-1</serial>",
        "<serial>1.5</serial>",
        "<serial>18446744073709551616</serial>",
        "<serials>-1</serials>",
        "<size>4294967296</size>",
        "<port>65536</port>",
        "<level>256</level>",
    )

private fun decoded(content: String): Decoding<Reading> =
    codec.decode(Reading.serializer(), "<Reading>$content</Reading>".encodeToByteString())

class XmlNumbersTest : FunSpec({
    test("unsigned numbers are written and read in their whole range") {
        val text = codec.encode(Reading.serializer(), largest).decodeToString()

        text shouldContain "<serial>18446744073709551615</serial>"
        text shouldContain "<serials>9223372036854775807</serials><serials>9223372036854775808</serials>"
        text shouldContain "<size>3000000000</size><port>65535</port><level>255</level>"
        codec.decode(Reading.serializer(), text.encodeToByteString()) shouldBe Decoding.Decoded(largest)
    }

    test("a document that is a single unsigned number is read and written") {
        val text = codec.encode(ULong.serializer(), ULong.MAX_VALUE)

        text.decodeToString() shouldContain "18446744073709551615"
        codec.decode(ULong.serializer(), text) shouldBe Decoding.Decoded(ULong.MAX_VALUE)
    }

    test("a document that is a single decimal number is read and written") {
        val amount = codec.encode(Double.serializer(), AMOUNT)
        val ratio = codec.encode(Float.serializer(), RATIO)

        codec.decode(Double.serializer(), amount) shouldBe Decoding.Decoded(AMOUNT)
        codec.decode(Float.serializer(), ratio) shouldBe Decoding.Decoded(RATIO)
    }

    test("the numbers of a serializer written by hand are checked like those of a generated one") {
        val counter = codec.encode(CounterSerializer, ULong.MAX_VALUE)
        val reading = codec.encode(OptionalReadingSerializer, largest)
        val negative = counter.decodeToString().replace(oldValue = ULong.MAX_VALUE.toString(), newValue = "-1")

        counter.decodeToString() shouldContain "<count>18446744073709551615</count>"
        codec.decode(CounterSerializer, counter) shouldBe Decoding.Decoded(ULong.MAX_VALUE)
        codec.decode(CounterSerializer, negative.encodeToByteString()).shouldBeInstanceOf<Decoding.Failed>()
        reading.decodeToString() shouldContain "<serial>18446744073709551615</serial>"
        codec.decode(OptionalReadingSerializer, reading) shouldBe Decoding.Decoded(largest)
    }

    test("a strategy that only reads checks the numbers as well") {
        val strategy = object : DeserializationStrategy<Reading> by Reading.serializer() {}
        val content = "<Reading><amount>-1500</amount></Reading>"

        codec.decode(strategy, content.encodeToByteString()) shouldBe Decoding.Decoded(Reading(amount = AMOUNT))
        val endless = content.replace(oldValue = "-1500", newValue = "NaN").encodeToByteString()
        codec.decode(strategy, endless).shouldBeInstanceOf<Decoding.Failed>()
    }

    test("decimal numbers of XML Schema are read with blanks and a sign") {
        decoded("<amount> -1.5e3 </amount><ratio>.5</ratio><count>+7</count><whole>007</whole>") shouldBe
            Decoding.Decoded(Reading(amount = AMOUNT, ratio = RATIO, count = COUNT, whole = COUNT.toLong()))
    }

    refused.forEach { content ->
        test("a number that does not fit its type is refused: $content") {
            decoded(content).shouldBeInstanceOf<Decoding.Failed>()
        }
    }

    test("a number of a polymorphic type that is not finite is refused in both directions") {
        val group = Shape.Group(listOf(Shape.Circle(radius = AMOUNT)))
        val text = codec.encode(Shape.serializer(), group).decodeToString()

        codec.decode(Shape.serializer(), text.encodeToByteString()) shouldBe Decoding.Decoded(group)
        listOf("NaN", "INF", "-INF").forEach { word ->
            val content = text.replace(oldValue = AMOUNT.toString(), newValue = word)
            codec.decode(Shape.serializer(), content.encodeToByteString()).shouldBeInstanceOf<Decoding.Failed>()
        }
        shouldThrow<IllegalArgumentException> {
            codec.encode(Shape.serializer(), Shape.Group(listOf(Shape.Circle(radius = Double.NaN))))
        }
    }

    test("a number of single precision is written and read") {
        val gauge = Gauge(ratio = RATIO, steps = listOf(RATIO, -RATIO))
        val content = codec.encode(Gauge.serializer(), gauge)

        content.decodeToString() shouldContain "<ratio>0.5</ratio><steps>0.5</steps><steps>-0.5</steps>"
        codec.decode(Gauge.serializer(), content) shouldBe Decoding.Decoded(gauge)
    }

    test("one number that is not finite is refused whatever follows it") {
        val gauge = Gauge(ratio = Float.NaN, steps = listOf(RATIO))
        val reading = Reading(amount = Double.NaN, parts = listOf(AMOUNT))

        shouldThrow<IllegalArgumentException> { codec.encode(Gauge.serializer(), gauge) }
        shouldThrow<IllegalArgumentException> { codec.encode(Reading.serializer(), reading) }
    }

    test("a number that is not finite is not written") {
        listOf(
            Reading(amount = Double.NaN),
            Reading(ratio = Float.POSITIVE_INFINITY),
            Reading(parts = listOf(Double.NEGATIVE_INFINITY)),
        ).forEach { reading ->
            shouldThrow<IllegalArgumentException> { codec.encode(Reading.serializer(), reading) }
        }
    }
})
