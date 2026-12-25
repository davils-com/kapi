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

import com.davils.kapi.runtime.core.codec.fixture.Measures
import com.davils.kapi.runtime.core.codec.fixture.Pet
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private const val FIVE: Int = 5

private const val HUNDREDS: Int = 200

private val kept: List<String> = listOf(
    "12345678901234567890123",
    "0.1234567890123456789012",
    "1e300",
    "5.0",
    "-0",
    "[]",
    "{}",
    "null",
)

private const val JSON: String = "application/json"

private const val PAST_ULONG: String = "18446744073709551717"

private val refusedLiterals: List<String> = listOf(
    "NaN", "Infinity", "-Infinity", "abc", "0123", "01", "+1", "1.", ".5", "1f", "1d", "0x1p3", "TRUE", "True", "-",
    "1e", "1e+", "1.e1", "--1", "1e999", "-1e999", "nul", "tru e",
)

private val refusedTexts: List<String> = listOf(
    "", " ", "{", "[", "[1", "[1,", "[1,]", "[1 2]", "[,1]", """{"a"}""", """{"a":}""", """{"a":1,}""", "{a:1}",
    """{"a":1 "b":2}""", """{"a":1,"a":2}""", "1 2", "]", """"a""", """"\x"""", """"\u12"""", """"\u12g4"""",
    """"\""", "// a\n1", "/* a */ 1",
)

private val refusedFields: List<String> = listOf(
    """{"whole":"5"}""", """{"whole":5.5}""", """{"whole":18446744073709551716}""", """{"whole":1e30}""",
    """{"whole":18446744073709551716e0}""", """{"whole":9223372036854775808}""", """{"small":128}""",
    """{"serial":-1}""", """{"serial":18446744073709551616}""", """{"ratio":"1"}""", """{"ratio":NaN}""",
    """{"isOpen":"true"}""", """{"isOpen":1}""", """{"counts":["1"]}""", """{"counts":[4294967297]}""",
    """{"sizes":{"a":"1"}}""", """{"whole":true}""", """{"whole":1,"whole":2}""",
)

private fun element(text: String, codecs: Codecs = Codecs.Default): Decoding<JsonElement> =
    codecs.decode(JsonElement.serializer(), text.encodeToByteString(), JSON)

private fun measures(text: String): Decoding<Measures> =
    Codecs.Default.decode(Measures.serializer(), text.encodeToByteString(), JSON)

private fun rewritten(text: String): String {
    val decoded = element(text).shouldBeInstanceOf<Decoding.Decoded<JsonElement>>()
    val codec = Codecs.Default.codecFor(JSON).shouldNotBeNull()
    return codec.encode(JsonElement.serializer(), decoded.value).decodeToString()
}

@OptIn(ExperimentalSerializationApi::class)
class JsonStrictnessTest : FunSpec({
    refusedLiterals.forEach { literal ->
        test("the word $literal is no JSON value in a free-form field") {
            element("""{"a":$literal}""").shouldBeInstanceOf<Decoding.Failed>()
        }
    }

    refusedTexts.forEach { text ->
        test("the text <$text> is no JSON") {
            element(text).shouldBeInstanceOf<Decoding.Failed>()
        }
    }

    refusedFields.forEach { text ->
        test("the typed fields of $text are refused") {
            measures(text).shouldBeInstanceOf<Decoding.Failed>()
        }
    }

    kept.forEach { text ->
        test("the free-form value $text is written as it was read") {
            rewritten(text) shouldBe text
        }
    }

    test("escapes and whitespace are read as RFC 8259 defines them") {
        val text = """ { "a\"\\\/\b\f\n\r\tA\u00e9" : [ true , false , null ] } """

        rewritten(text) shouldBe """{"a\"\\/\b\f\n\r\tAé":[true,false,null]}"""
    }

    test("an integer may have a fraction of zeros or an exponent") {
        val content = """{"whole":5.0,"small":-1.20e1,"serial":18446744073709551615,"counts":[50e-1,2e2,0.0]}"""

        measures(content) shouldBe Decoding.Decoded(
            Measures(whole = FIVE.toLong(), small = -12, serial = ULong.MAX_VALUE, counts = listOf(FIVE, HUNDREDS, 0)),
        )
        measures("""{"whole":-9223372036854775808,"ratio":5}""") shouldBe
            Decoding.Decoded(Measures(whole = Long.MIN_VALUE, ratio = 5.0))
    }

    test("a number past 64 bits reaches a real field and is refused where a union would read an integer") {
        measures("""{"ratio":$PAST_ULONG}""") shouldBe Decoding.Decoded(Measures(ratio = 1.8446744073709552E19))
        val content = """{"name":"Rex","tag":null,"other":[$PAST_ULONG]}""".encodeToByteString()

        Codecs.Default.decode(Pet.serializer(), content, JSON) shouldBe Decoding.Decoded(Pet("Rex"))
    }

    test("a text or a flag is read by the serializer that expects it") {
        val texts = """["5","true"]""".encodeToByteString()

        Codecs.Default.decode(ListSerializer(String.serializer()), texts, JSON) shouldBe
            Decoding.Decoded(listOf("5", "true"))
        measures("""{"isOpen":true}""") shouldBe Decoding.Decoded(Measures(isOpen = true))
    }

    test("the JSON of the application may allow more than RFC 8259") {
        val codecs = codecs {
            json = Json {
                isLenient = true
                allowComments = true
                allowTrailingComma = true
                allowSpecialFloatingPointValues = true
            }
        }
        val content = """{ratio: NaN, /* the size */ whole: "5", counts: [1, 2,], } // end"""

        val decoded = codecs.decode(Measures.serializer(), content.encodeToByteString(), JSON)

        val measures = decoded.shouldBeInstanceOf<Decoding.Decoded<Measures>>().value
        measures.ratio.isNaN() shouldBe true
        measures.whole shouldBe FIVE
        measures.counts shouldBe listOf(1, 2)
        element("[1, // open", codecs).shouldBeInstanceOf<Decoding.Failed>()
        element("[1, /* open", codecs).shouldBeInstanceOf<Decoding.Failed>()
        element("{:1}", codecs).shouldBeInstanceOf<Decoding.Failed>()
    }
})
