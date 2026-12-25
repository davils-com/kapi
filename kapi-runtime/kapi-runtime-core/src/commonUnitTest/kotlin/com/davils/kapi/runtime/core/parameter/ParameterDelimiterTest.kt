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

package com.davils.kapi.runtime.core.parameter

import com.davils.kapi.runtime.core.parameter.fixture.COLOR
import com.davils.kapi.runtime.core.parameter.fixture.entry
import com.davils.kapi.runtime.core.parameter.fixture.format
import com.davils.kapi.runtime.core.parameter.fixture.query
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

private const val NAME: String = "name"

private const val EMPTY: String = ""

private const val PIPED: String = "x|y"

private const val SPACED: String = "x y"

private const val COMMA_PART: String = "a,b"

private const val ENCODED_COMMA: String = "a%2Cb"

private val parts: List<String> = listOf(COMMA_PART, PIPED, "x;y", "x=y", "x.y", SPACED, "x%2Cy+z", EMPTY, "é")

private val list: ParameterValue = ParameterValue.Items(parts)

private val record: ParameterValue = ParameterValue.Fields(
    mapOf(NAME to "x,tenant,other", "note" to "|;=. +%2C", "tenant" to "acme", "empty" to EMPTY),
)

private val names: Set<String> = setOf(NAME, "note", "tenant", "empty")

private val oneEmpty: ParameterValue = ParameterValue.Items(listOf(EMPTY))

private val pathFormats: List<ParameterFormat> = listOf(
    format(ParameterStyle.Simple),
    format(ParameterStyle.Simple, isExploded = true),
    format(ParameterStyle.Label),
    format(ParameterStyle.Matrix),
    format(ParameterStyle.Matrix, isExploded = true),
)

private val formFormats: List<ParameterFormat> = listOf(
    format(ParameterStyle.Form),
    format(ParameterStyle.Form, isExploded = true),
    format(ParameterStyle.DeepObject, isExploded = true),
)

private val delimitedStyles: Map<ParameterStyle, String> =
    mapOf(ParameterStyle.SpaceDelimited to SPACED, ParameterStyle.PipeDelimited to PIPED)

private fun ParameterFormat.sent(value: ParameterValue, shape: ParameterShape): ParameterReading {
    val named = entries(value).zip(queryEntries(value)) { plain, sent -> entry(value = sent.value, name = plain.name) }
    return readRawEntries(entries = query(named), shape = shape, fields = names)
}

class ParameterDelimiterTest : FunSpec({
    context("a path") {
        pathFormats.forEach { format ->
            test("carries delimiters inside the parts of a list and an object as $format") {
                val listed = format.pathSegmentOrNull(list).shouldNotBeNull()
                val recorded = format.pathSegmentOrNull(record).shouldNotBeNull()

                format.readRawPath(listed, ParameterShape.Items) shouldBe ParameterReading.Present(list)
                format.readRawPath(recorded, ParameterShape.Fields) shouldBe ParameterReading.Present(record)
            }
        }

        test("carries no dot inside a part of an exploded label, which would split it") {
            val label = format(ParameterStyle.Label, isExploded = true)
            val dotted = ParameterValue.Items(listOf("x.y", "z"))

            label.pathSegmentOrNull(dotted) shouldBe null
            label.pathSegmentOrNull(ParameterValue.Fields(mapOf("a.b" to "c"))) shouldBe null
            label.pathSegmentOrNull(ParameterValue.Text("x.y")) shouldBe ".x.y"
            label.readRawPath("%2Ex%2ey", ParameterShape.Items) shouldBe
                ParameterReading.Present(ParameterValue.Items(listOf("x", "y")))
        }

        test("refuses an empty segment and a list with one empty item, but for an exploded matrix") {
            val matrix = format(ParameterStyle.Matrix, isExploded = true)
            val none = ParameterValue.Items(emptyList())

            format(ParameterStyle.Simple).pathSegmentOrNull(ParameterValue.Text(EMPTY)) shouldBe null
            format(ParameterStyle.Simple).pathSegmentOrNull(none) shouldBe null
            matrix.pathSegmentOrNull(none) shouldBe null
            listOf(ParameterStyle.Simple, ParameterStyle.Label, ParameterStyle.Matrix).forEach { style ->
                format(style).pathSegmentOrNull(oneEmpty) shouldBe null
            }
            matrix.pathSegmentOrNull(oneEmpty) shouldBe ";color="
            matrix.readRawPath(";color=", ParameterShape.Items) shouldBe ParameterReading.Present(oneEmpty)
        }

        test("reads a matrix part without an assignment as empty and decodes its name") {
            val matrix = ParameterFormat(name = "a b", style = ParameterStyle.Matrix, isExploded = true)

            matrix.readRawPath(";a%20b;a%20b=1", ParameterShape.Items) shouldBe
                ParameterReading.Present(ParameterValue.Items(listOf(EMPTY, "1")))
            matrix.readRawPath(";R;G=1", ParameterShape.Fields) shouldBe
                ParameterReading.Present(ParameterValue.Fields(mapOf("R" to EMPTY, "G" to "1")))
        }

        test("is malformed when a part, a name or a text is no percent-encoded UTF-8") {
            val simple = format(ParameterStyle.Simple, isExploded = true)
            val matrix = format(ParameterStyle.Matrix)

            simple.readRawPath("%ff", ParameterShape.Text) shouldBe ParameterReading.Malformed
            simple.readRawPath("a,%ff", ParameterShape.Items) shouldBe ParameterReading.Malformed
            simple.readRawPath("%ff=a", ParameterShape.Fields) shouldBe ParameterReading.Malformed
            simple.readRawPath("a=%ff", ParameterShape.Fields) shouldBe ParameterReading.Malformed
            matrix.readRawPath(";%ff=a", ParameterShape.Text) shouldBe ParameterReading.Malformed
            simple.readRawPath(null, ParameterShape.Text) shouldBe ParameterReading.Absent
        }
    }

    context("a query") {
        formFormats.forEach { format ->
            test("carries delimiters inside the parts of a list and an object as $format") {
                format.sent(list, ParameterShape.Items) shouldBe ParameterReading.Present(list)
                format.sent(record, ParameterShape.Fields) shouldBe ParameterReading.Present(record)
                format.sent(oneEmpty, ParameterShape.Items) shouldBe ParameterReading.Present(oneEmpty)
            }
        }

        test("encodes a comma inside a part and leaves the one between two parts, also with allowReserved") {
            val value = ParameterValue.Items(listOf(COMMA_PART, "c/d"))

            format(ParameterStyle.Form).queryText(value) shouldBe "color=a%2Cb,c%2Fd"
            format(ParameterStyle.Form, isReservedAllowed = true).queryText(value) shouldBe "color=a%2Cb,c/d"
        }

        test("reads the encoded comma of a foreign client as part of the item") {
            val entries = mapOf(COLOR to listOf("a%2Cb,c+d"))

            format(ParameterStyle.Form).readRawEntries(entries, ParameterShape.Items) shouldBe
                ParameterReading.Present(ParameterValue.Items(listOf(COMMA_PART, "c d")))
        }

        delimitedStyles.forEach { [style, part] ->
            test("carries whatever is not the delimiter as $style and refuses the delimiter") {
                val format = format(style)
                val value = ParameterValue.Items(listOf(COMMA_PART, "x=y"))
                val split = ParameterValue.Items(listOf(part, "z"))

                format.sent(value, ParameterShape.Items) shouldBe ParameterReading.Present(value)
                format.sent(oneEmpty, ParameterShape.Items) shouldBe ParameterReading.Present(oneEmpty)
                format.entriesOrNull(value) shouldBe format.entries(value)
                format.entriesOrNull(split) shouldBe null
                format.entriesOrNull(ParameterValue.Fields(mapOf(NAME to part))) shouldBe null
                format.entriesOrNull(ParameterValue.Text(part)) shouldBe listOf(entry(part))
                format(style, isExploded = true).entriesOrNull(split) shouldNotBe null
            }
        }

        test("refuses an encoded delimiter that allowReserved would send as it is") {
            val piped = ParameterValue.Items(listOf("x%7cy"))

            format(ParameterStyle.PipeDelimited, isReservedAllowed = true).entriesOrNull(piped) shouldBe null
            format(ParameterStyle.PipeDelimited).entriesOrNull(piped) shouldNotBe null
        }

        test("refuses a bracket in the name of a field of a deep object") {
            val deep = format(ParameterStyle.DeepObject, isExploded = true)

            deep.entriesOrNull(ParameterValue.Fields(mapOf("a][b" to "1"))) shouldBe null
            deep.entriesOrNull(record) shouldBe deep.entries(record)
        }

        test("is malformed when a value of the parameter is no percent-encoded UTF-8, and only then") {
            val entries = mapOf(COLOR to listOf("a,%ff"), "R" to listOf("%zz"), "other" to listOf("%ff"))
            val exploded = format(ParameterStyle.Form, isExploded = true)
            val malformed = ParameterReading.Malformed

            format(ParameterStyle.Form).readRawEntries(entries, ParameterShape.Items) shouldBe malformed
            format(ParameterStyle.PipeDelimited).readRawEntries(entries, ParameterShape.Items) shouldBe malformed
            exploded.readRawEntries(entries, ParameterShape.Items) shouldBe malformed
            exploded.readRawEntries(entries, ParameterShape.Fields, setOf("R")) shouldBe malformed
            exploded.readRawEntries(entries, ParameterShape.Fields, setOf("G")) shouldBe ParameterReading.Absent
        }
    }

    context("a header field") {
        test("refuses what would be read back as something else") {
            val simple = format(ParameterStyle.Simple)
            val exploded = format(ParameterStyle.Simple, isExploded = true)

            listOf(
                ParameterValue.Items(listOf(COMMA_PART)),
                ParameterValue.Items(listOf(" a")),
                ParameterValue.Fields(mapOf(NAME to COMMA_PART)),
                ParameterValue.Text("a "),
                oneEmpty,
            ).forEach { value -> simple.headerTextOrNull(value) shouldBe null }
            exploded.headerTextOrNull(ParameterValue.Fields(mapOf("a=b" to "c"))) shouldBe null
        }

        test("carries the other delimiters in lists and objects") {
            val items = ParameterValue.Items(listOf("x|y;z", "x=y.z", SPACED, EMPTY))
            val fields = ParameterValue.Fields(mapOf(NAME to "x|y;z=.", "note" to SPACED))

            listOf(false, true).forEach { isExploded ->
                val format = format(ParameterStyle.Simple, isExploded)

                format.readHeader(format.headerTextOrNull(items), ParameterShape.Items) shouldBe
                    ParameterReading.Present(items)
                format.readHeader(format.headerTextOrNull(fields), ParameterShape.Fields) shouldBe
                    ParameterReading.Present(fields)
            }
        }

        test("keeps the blanks after the commas of a text and has no limit of parts there") {
            val simple = format(ParameterStyle.Simple)
            val date = "Sat, 01 Jan 2000 00:00:00 GMT"
            val commas = ",".repeat(Short.MAX_VALUE.toInt())

            simple.readHeader(" $date ", ParameterShape.Text) shouldBe
                ParameterReading.Present(ParameterValue.Text(date))
            simple.readHeader(commas, ParameterShape.Text) shouldBe
                ParameterReading.Present(ParameterValue.Text(commas))
        }
    }

    context("a cookie") {
        listOf(false, true).forEach { isExploded ->
            test("carries delimiters inside the parts in the form style with explode $isExploded") {
                val format = format(ParameterStyle.Form, isExploded)

                format.readCookie(format.cookieTextOrNull(list), ParameterShape.Items) shouldBe
                    ParameterReading.Present(list)
                format.readCookie(format.cookieTextOrNull(record), ParameterShape.Fields, names) shouldBe
                    ParameterReading.Present(record)
                format.readCookie(format.cookieTextOrNull(oneEmpty), ParameterShape.Items) shouldBe
                    ParameterReading.Present(oneEmpty)
            }
        }

        test("refuses a comma inside a part where nothing is encoded") {
            val raw = format(ParameterStyle.Cookie)
            val value = ParameterValue.Items(listOf(COMMA_PART))

            raw.cookieTextOrNull(value) shouldBe null
            raw.cookieEntriesOrNull(ParameterValue.Text(COMMA_PART)) shouldBe listOf(entry(COMMA_PART))
            format(ParameterStyle.Cookie, isExploded = true).cookieTextOrNull(value) shouldBe "color=a,b"
            format(ParameterStyle.PipeDelimited).cookieTextOrNull(ParameterValue.Items(listOf(PIPED))) shouldBe null
        }

        test("reads an encoded comma as part of the item") {
            format(ParameterStyle.Form).readCookie("color=$ENCODED_COMMA,c", ParameterShape.Items) shouldBe
                ParameterReading.Present(ParameterValue.Items(listOf(COMMA_PART, "c")))
        }
    }
})
