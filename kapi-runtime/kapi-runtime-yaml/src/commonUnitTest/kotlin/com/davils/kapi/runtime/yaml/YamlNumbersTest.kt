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

package com.davils.kapi.runtime.yaml

import com.davils.kapi.runtime.core.codec.Decoding
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

private const val SMALL: Int = 5

private val codec: YamlCodec = yamlCodec()

private val serials: List<ULong> = listOf(0u, Long.MAX_VALUE.toULong(), Long.MAX_VALUE.toULong() + 1u, ULong.MAX_VALUE)

private fun free(text: String): Decoding<JsonElement> =
    codec.decode(JsonElement.serializer(), text.encodeToByteString())

private fun written(literal: String): String {
    val content = codec.encode(JsonElement.serializer(), JsonUnquotedLiteral(literal))
    return content.decodeToString().trim()
}

class YamlNumbersTest : FunSpec({
    serials.forEach { serial ->
        test("an unsigned number is written and read exactly: $serial") {
            val content = codec.encode(ULong.serializer(), serial)

            content.decodeToString().trim() shouldBe serial.toString()
            codec.decode(ULong.serializer(), content) shouldBe Decoding.Decoded(serial)
        }
    }

    listOf("-1", "18446744073709551616", "1.5", ".nan").forEach { text ->
        test("what is no unsigned number is refused: $text") {
            codec.decode(ULong.serializer(), text.encodeToByteString()).shouldBeInstanceOf<Decoding.Failed>()
        }
    }

    listOf("1.5", "-0.10", "1.5E+3", "12345678901234567.891", "123456789012345678901234567890").forEach { number ->
        test("a number of free-form content keeps every digit: $number") {
            free("size: $number") shouldBe Decoding.Decoded(Json.parseToJsonElement("""{"size":$number}"""))
            written(number) shouldBe number
        }
    }

    test("a number with more characters than the limit is refused in both directions") {
        val short = yamlCodec { limits { maximumNumberLength = SMALL } }
        val number = "1.500"

        val content = short.encode(JsonElement.serializer(), JsonUnquotedLiteral(number))

        content.decodeToString().trim() shouldBe number
        short.decode(JsonElement.serializer(), "${number}0".encodeToByteString()).shouldBeInstanceOf<Decoding.Failed>()
        shouldThrow<SerializationException> {
            short.encode(JsonElement.serializer(), JsonUnquotedLiteral("${number}0"))
        }
    }

    listOf("true", "false", "null").forEach { word ->
        test("a word is written as the word, and as a quoted text when it is a text: $word") {
            val literal = Json.parseToJsonElement(word)
            val content = codec.encode(JsonElement.serializer(), literal)
            val text = codec.encode(JsonElement.serializer(), JsonPrimitive(word))

            content.decodeToString().trim() shouldBe word
            free(word) shouldBe Decoding.Decoded(literal)
            codec.decode(JsonElement.serializer(), text) shouldBe Decoding.Decoded(JsonPrimitive(word))
        }
    }

    test("a number in a notation of YAML alone is read as its value") {
        free("[0x10, 0o17, +5, .5]") shouldBe Decoding.Decoded(Json.parseToJsonElement("[16, 15, 5, 0.5]"))
    }

    listOf(".nan", ".inf", "-.inf", "1e999", "0xFFFFFFFFFFFFFFFFFF").forEach { text ->
        test("a number JSON cannot hold is refused: $text") {
            free(text).shouldBeInstanceOf<Decoding.Failed>()
        }
    }

    test("an alias that expands beyond the limits is refused and one within them is read") {
        val limited = yamlCodec { limits { maximumAliasExpansion = SMALL.toLong() } }
        val content = listOf("a: &a [1, 2, 3]", "b: *a", "c: *a", "d: *a").joinToString("\n")

        limited.decode(JsonElement.serializer(), content.encodeToByteString()).shouldBeInstanceOf<Decoding.Failed>()
        free("a: &a [1]\nb: *a") shouldBe Decoding.Decoded(Json.parseToJsonElement("""{"a":[1],"b":[1]}"""))
    }

    test("a key that is no string and a value beyond the limits are refused") {
        val nested = (1..SMALL).fold<Int, JsonElement>(JsonPrimitive(1)) { inner, _ ->
            Json.parseToJsonElement(
                "[$inner]",
            )
        }
        val shallow = yamlCodec { limits { maximumDepth = SMALL } }
        val few = yamlCodec {
            limits {
                maximumNodes = 1
                maximumAliasExpansion = 1
            }
        }

        free("1: a").shouldBeInstanceOf<Decoding.Failed>()
        shouldThrow<SerializationException> { shallow.encode(JsonElement.serializer(), nested) }
        shouldThrow<SerializationException> { few.encode(JsonElement.serializer(), nested) }
    }
})
