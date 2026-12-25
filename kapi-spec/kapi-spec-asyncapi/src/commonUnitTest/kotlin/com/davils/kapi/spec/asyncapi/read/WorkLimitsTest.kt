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

package com.davils.kapi.spec.asyncapi.read

import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kapi.spec.asyncapi.Reading
import com.davils.kapi.spec.asyncapi.fixture.codes
import com.davils.kapi.spec.asyncapi.fixture.head
import com.davils.kapi.spec.asyncapi.fixture.reading
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.types.shouldBeInstanceOf

private const val REPETITIONS: Int = 30

private fun schemaOf(keyword: String): List<String> = listOf(
    "components:",
    "  schemas:",
    "    Chat: {type: object, properties: {name: {type: string, $keyword}}}",
)

class WorkLimitsTest : FunSpec({
    context("a document that repeats a long text through an alias") {
        test("ends the reading with a finding") {
            val reference = "#/components/schemas/" + "a".repeat(n = 2_000)
            val properties = List(REPETITIONS) { index -> "        p$index: *long" }
            val lines = listOf(
                "components:",
                "  schemas:",
                "    Chat:",
                "      properties:",
                $$"        first: &long {$ref: '$$reference'}",
            )

            val reading = reading(head + lines + properties) { limits { maximumAliasExpansion = 100 } }

            reading.codes() shouldContain DiagnosticCodes.LIMIT_NODES
        }
    }

    context("a pattern of a schema") {
        test("that is longer than the limit is refused") {
            val lines = head + schemaOf("pattern: 'aaaaaaaaa'")

            val reading = reading(lines) { limits { maximumPatternLength = 8 } }

            reading.shouldBeInstanceOf<Reading.Invalid>()
            reading.codes() shouldContainExactly listOf(DiagnosticCodes.LIMIT_PATTERN_LENGTH)
        }

        test("that is no regular expression is refused") {
            val reading = reading(head + schemaOf("pattern: '(['"))

            reading.shouldBeInstanceOf<Reading.Invalid>()
            reading.codes() shouldContainExactly listOf(DiagnosticCodes.SCHEMA_PATTERN_INVALID)
        }

        test("that kapi cannot match is noted") {
            val reading = reading(head + schemaOf("pattern: '(?=a)'"))

            reading.shouldBeInstanceOf<Reading.Read>()
            reading.codes() shouldContainExactly listOf(DiagnosticCodes.SCHEMA_PATTERN_UNSUPPORTED)
        }

        test("that is a key of patternProperties is checked as well") {
            val reading = reading(head + schemaOf("patternProperties: {'([': {type: string}}"))

            reading.codes() shouldContainExactly listOf(DiagnosticCodes.SCHEMA_PATTERN_INVALID)
        }

        test("that is only the name of a property is no pattern") {
            val reading = reading(head + schemaOf("properties: {pattern: {type: string}}"))

            reading.codes().shouldBeEmpty()
        }
    }
})
