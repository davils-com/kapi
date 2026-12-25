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

package com.davils.kapi.spec.schema

import com.davils.kapi.spec.core.diagnostic.DocumentUri
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

private const val STEPS: Long = 40L
private const val NAMES: Int = 1_000
private const val ITEMS: Int = 50
private const val NAME_LENGTH: Int = 300
private const val TEXT_LENGTH: Int = 65_536
private const val FEW_STATES: Int = 100
private const val FEW_CHARACTERS: Int = 400
private const val REFERENCES: Int = 8
private const val LONG_IDENTIFIER: Int = 100
private const val NESTING: Int = 6
private const val ABC: String = "\"abc\""

private fun names(count: Int): List<String> = (0 until count).map { index -> "n$index" }

private fun quoted(names: List<String>): String = names.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }

class WorkLimitsTest : FunSpec({
    test("a count with a huge exponent is decided without writing it out") {
        val schema = """{"maxLength": 1e999999999999999, "minItems": 0e999999999999999, "maxItems": 12e2}"""
        schemaOf(schema).accepts(ABC) shouldBe true
        schemaOf("""{"minLength": 1e999999999999999}""").accepts(ABC) shouldBe false
        schemaOf("""{"minLength": 3e0}""").accepts(ABC) shouldBe true
    }

    test("alternatives that all fail keep no more errors than may be reported") {
        val items = JsonArray(List(ITEMS) { index -> JsonPrimitive(index) })
        val branch = """{"items": {"type": "string"}}"""
        listOf("anyOf", "oneOf").forEach { keyword ->
            withClue(keyword) {
                val failing = """{"$keyword": [$branch, $branch]}"""
                schemaOf(failing) { limits { maximumErrors = 2 } }.refusalOf(items).reason shouldBe
                    RefusalReason.ReportedErrors
                val matching = """{"$keyword": [$branch, $branch, {"type": "array"}]}"""
                val compiled = schemaOf(matching) {
                    limits {
                        maximumErrors = 2
                        maximumEvaluationSteps = STEPS
                    }
                }
                compiled.validate(items).isValid shouldBe true
            }
        }
    }

    test("a keyword pays for its names, not only for itself") {
        val properties = names(NAMES).joinToString { """"$it": true""" }
        val dependencies = names(NAMES).joinToString { """"$it": ["a"]""" }
        val long = "n".repeat(NAME_LENGTH * NAME_LENGTH)
        listOf(
            """{"properties": {$properties}}""" to "{}",
            """{"dependentRequired": {$dependencies}}""" to "{}",
            """{"dependentRequired": {"a": ${quoted(names(NAMES))}}}""" to """{"a": 1}""",
            """{"required": ["$long"]}""" to "{}",
            """{"properties": {"a": true}, "additionalProperties": true}""" to """{"$long": 1}""",
        ).forEach { [schema, value] ->
            withClue(schema.take(NAMES / ITEMS)) {
                schemaOf(schema) { limits { maximumEvaluationSteps = STEPS } }.refusalOf(json(value)).reason shouldBe
                    RefusalReason.EvaluationSteps
            }
        }
    }

    test("a format pays for the work its text causes") {
        listOf(
            "idn-hostname" to "ü".repeat(NAME_LENGTH),
            "idn-email" to "a@" + "ü".repeat(NAME_LENGTH),
            "regex" to "a".repeat(NAMES),
            "regex" to "\\\\p{L}",
            "uri" to "a".repeat(NAMES),
        ).forEach { [format, text] ->
            withClue(format) {
                val compiled = schemaOf("""{"format": "$format"}""") {
                    isFormatAsserted = true
                    limits { maximumEvaluationSteps = STEPS }
                }
                compiled.refusalOf(json("\"$text\"")).reason shouldBe RefusalReason.EvaluationSteps
            }
        }
    }

    test("equal items that share one long text are compared without reading it again") {
        val text = JsonPrimitive("a".repeat(TEXT_LENGTH))
        val items = JsonArray(List(ITEMS) { index -> JsonArray(listOf(text, JsonPrimitive(index))) })
        val compiled = schemaOf("""{"uniqueItems": true}""") {
            limits { maximumEvaluationSteps = TEXT_LENGTH / STEPS }
        }
        compiled.validate(items).isValid shouldBe true
        compiled.validate(JsonArray(items + items.first())).isValid shouldBe false
    }

    test("a constant with too many nodes is refused before it is read") {
        val constant = nested(open = "[", center = "1, 1", close = "]", depth = NESTING)
        val diagnostics = diagnosticsOf("""{"const": $constant}""") {
            limits {
                maximumLiteralNodes = 2
                maximumSchemaDepth = 2
            }
        }
        diagnostics.map { it.code } shouldBe listOf(DiagnosticCodes.LIMIT_EXCEEDED)
        diagnostics.single().pointerText() shouldBe "/const"
    }

    test("the patterns of a schema share one limit") {
        val patterns = (1..REFERENCES).joinToString { index -> """{"pattern": "a{$index}[b-f]{20}"}""" }
        val schema = """{"allOf": [$patterns]}"""
        schemaOf(schema).subschemas shouldBe REFERENCES + 1
        codesOf(schema) { limits { maximumPatternStates = FEW_STATES } } shouldBe
            listOf(DiagnosticCodes.LIMIT_EXCEEDED)
        codesOf("""{"pattern": "\\p{L}"}""") { limits { maximumPatternStates = FEW_STATES } } shouldBe
            listOf(DiagnosticCodes.LIMIT_EXCEEDED)
        val repeated = List(REFERENCES) { """{"pattern": "a{20}"}""" }.joinToString()
        schemaOf("""{"allOf": [$repeated]}""") { limits { maximumPatternStates = FEW_STATES } }.subschemas shouldBe
            REFERENCES + 1
    }

    test("a long identifier is not multiplied by the references that build on it") {
        val references = (1..REFERENCES).joinToString { $$"""{"$ref": "#/$defs/a"}""" }
        val identifier = "https://example.com/" + "a".repeat(LONG_IDENTIFIER)
        val schema = $$"""{"$id": "$$identifier", "$defs": {"a": {}}, "allOf": [$$references]}"""
        schemaOf(schema).accepts("1") shouldBe true
        codesOf(schema) { limits { maximumUriCharacters = FEW_CHARACTERS } } shouldBe
            listOf(DiagnosticCodes.LIMIT_EXCEEDED)
    }

    test("the loader is asked for no more documents than a compilation may read") {
        val references = (1..REFERENCES).joinToString { index -> $$"""{"$ref": "https://example.com/$$index"}""" }
        val asked = ArrayList<DocumentUri>()
        val diagnostics = diagnosticsOf("""{"allOf": [$references]}""") {
            loader = SchemaLoader { uri ->
                asked += uri
                null
            }
            limits { maximumDocuments = 2 }
        }
        asked.size shouldBe 2
        diagnostics.map { it.code } shouldContain DiagnosticCodes.LIMIT_EXCEEDED
    }

    test("references into parts no keyword describes are resolved from any direction") {
        val inner = """{"properties": {"b": {"properties": {"c": {"type": "string"}}}}}"""
        val outer = $$"""{"x": {"a": $$inner}, "allOf": [{"$ref": "#/x/a/properties/b/properties/c"}, """ +
            $$"""{"$ref": "#/x/a/properties/b"}, {"$ref": "#/x/a"}]}"""
        val compiled = schemaOf(outer)
        compiled.accepts("\"text\"") shouldBe true
        compiled.errorsOf("1").single().absoluteKeywordLocation shouldContain "#/x/a/properties/b/properties/c/type"
        compiled.validate(json("1")).shouldBeInstanceOf<Validation.Invalid>()
    }
})
