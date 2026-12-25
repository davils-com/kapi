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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.BodyDocument
import com.davils.kapi.codegen.core.fixture.FormText
import com.davils.kapi.codegen.core.fixture.KeywordCase
import com.davils.kapi.codegen.core.fixture.KeywordProbe
import com.davils.kapi.codegen.core.fixture.ServedBodies
import com.davils.kapi.codegen.core.model.SchemaKeywords
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val NUMBER: String = """{"type":"integer"}"""

private const val TEXT: String = """{"type":"string"}"""

private const val LIST: String = """{"type":"array","items":{"type":"string"}}"""

private const val PAIR: String =
    """{"type":"object","properties":{"a":{"type":"string"},"b":{"type":"string"}}}"""

private const val A: String = """{"a":"x"}"""

private val cases: List<KeywordCase> = listOf(
    KeywordCase(keyword = "minimum", base = NUMBER, rule = """{"minimum":5}""", broken = "1"),
    KeywordCase(keyword = "exclusiveMinimum", base = NUMBER, rule = """{"exclusiveMinimum":5}""", broken = "5"),
    KeywordCase(keyword = "maximum", base = NUMBER, rule = """{"maximum":5}""", broken = "6"),
    KeywordCase(keyword = "exclusiveMaximum", base = NUMBER, rule = """{"exclusiveMaximum":5}""", broken = "5"),
    KeywordCase(keyword = "multipleOf", base = NUMBER, rule = """{"multipleOf":3}""", broken = "4"),
    KeywordCase(keyword = "minLength", base = TEXT, rule = """{"minLength":2}""", broken = """"a""""),
    KeywordCase(keyword = "maxLength", base = TEXT, rule = """{"maxLength":2}""", broken = """"abc""""),
    KeywordCase(keyword = "pattern", base = TEXT, rule = """{"pattern":"^a"}""", broken = """"b""""),
    KeywordCase(keyword = "const", base = TEXT, rule = """{"const":"a"}""", broken = """"b""""),
    KeywordCase(keyword = "enum", base = TEXT, rule = """{"enum":["a"]}""", broken = """"b""""),
    KeywordCase(keyword = "minItems", base = LIST, rule = """{"minItems":2}""", broken = """["a"]"""),
    KeywordCase(keyword = "maxItems", base = LIST, rule = """{"maxItems":1}""", broken = """["a","b"]"""),
    KeywordCase(keyword = "uniqueItems", base = LIST, rule = """{"uniqueItems":true}""", broken = """["a","a"]"""),
    KeywordCase(
        keyword = "items",
        base = LIST,
        rule = """{"items":{"type":"string","maxLength":1}}""",
        broken = """["ab"]""",
    ),
    KeywordCase(
        keyword = "prefixItems",
        base = LIST,
        rule = """{"prefixItems":[{"const":"a"}]}""",
        broken = """["b"]""",
    ),
    KeywordCase(keyword = "contains", base = LIST, rule = """{"contains":{"const":"a"}}""", broken = """["b"]"""),
    KeywordCase(
        keyword = "minContains",
        base = LIST,
        rule = """{"contains":{"const":"a"},"minContains":2}""",
        broken = """["a"]""",
    ),
    KeywordCase(
        keyword = "maxContains",
        base = LIST,
        rule = """{"contains":{"const":"a"},"maxContains":1}""",
        broken = """["a","a"]""",
    ),
    KeywordCase(keyword = "required", base = PAIR, rule = """{"required":["b"]}""", broken = A),
    KeywordCase(
        keyword = "properties",
        base = PAIR,
        rule = """{"properties":{"c":{"const":1}}}""",
        broken = """{"c":2}""",
    ),
    KeywordCase(
        keyword = "additionalProperties",
        base = PAIR,
        rule = """{"additionalProperties":false}""",
        broken = """{"c":2}""",
    ),
    KeywordCase(keyword = "dependentRequired", base = PAIR, rule = """{"dependentRequired":{"a":["b"]}}""", broken = A),
    KeywordCase(keyword = "minProperties", base = PAIR, rule = """{"minProperties":2}""", broken = A),
    KeywordCase(keyword = "maxProperties", base = PAIR, rule = """{"maxProperties":0}""", broken = A),
    KeywordCase(
        keyword = "patternProperties",
        base = PAIR,
        rule = """{"patternProperties":{"^a":{"maxLength":0}}}""",
        broken = A,
    ),
    KeywordCase(keyword = "propertyNames", base = PAIR, rule = """{"propertyNames":{"maxLength":0}}""", broken = A),
    KeywordCase(
        keyword = "dependentSchemas",
        base = PAIR,
        rule = """{"dependentSchemas":{"a":{"required":["b"]}}}""",
        broken = A,
    ),
    KeywordCase(keyword = "not", base = PAIR, rule = """{"not":{"required":["a"]}}""", broken = A),
    KeywordCase(
        keyword = "if",
        base = PAIR,
        rule = """{"if":{"required":["a"]},"then":{"required":["b"]}}""",
        broken = A,
    ),
    KeywordCase(
        keyword = "else",
        base = PAIR,
        rule = """{"if":{"required":["b"]},"else":{"required":["b"]}}""",
        broken = A,
    ),
    KeywordCase(
        keyword = "allOf",
        base = PAIR,
        rule = """{"allOf":[{"required":["b"]}]}""",
        broken = A,
    ),
    KeywordCase(
        keyword = "anyOf",
        base = PAIR,
        rule = """{"anyOf":[{"required":["b"]},{"minProperties":2}]}""",
        broken = A,
    ),
    KeywordCase(
        keyword = "oneOf",
        base = PAIR,
        rule = """{"oneOf":[{"required":["b"]},{"minProperties":2}]}""",
        broken = A,
    ),
)

private val validating: Set<String> = setOf(
    "reference",
    "dynamicReference",
    "types",
    "minimum",
    "maximum",
    "multipleOf",
    "minLength",
    "maxLength",
    "pattern",
    "items",
    "prefixItems",
    "contains",
    "minContains",
    "maxContains",
    "minItems",
    "maxItems",
    "hasUniqueItems",
    "unevaluatedItems",
    "properties",
    "patternProperties",
    "additionalProperties",
    "propertyNames",
    "required",
    "dependentRequired",
    "dependentSchemas",
    "minProperties",
    "maxProperties",
    "unevaluatedProperties",
    "allOf",
    "anyOf",
    "oneOf",
    "not",
    "condition",
    "consequence",
    "alternative",
    "enumeration",
    "constant",
)

private val annotations: Set<String> = setOf(
    "id",
    "dialect",
    "anchor",
    "dynamicAnchor",
    "comment",
    "definitions",
    "format",
    "title",
    "description",
    "default",
    "examples",
    "isDeprecated",
    "isReadOnly",
    "isWriteOnly",
    "contentEncoding",
    "contentMediaType",
    "contentSchema",
    "discriminator",
    "xml",
    "externalDocs",
    "unknownKeywords",
    "extensions",
    "location",
    "place",
)

private val uncompiled: Set<String> = setOf(
    $$"$ref",
    $$"$dynamicRef",
    "then",
    "unevaluatedItems",
    "unevaluatedProperties",
)

private fun propertiesOf(type: Class<*>): Set<String> {
    val getters = type.methods.filter { method -> method.declaringClass == type && method.parameterCount == 0 }
    val names = getters.map { method -> method.name.removePrefix("get").replaceFirstChar(Char::lowercase) }
    return names.toSet() - setOf("hashCode", "toString")
}

private fun isReported(generation: Generation, case: KeywordCase): Boolean {
    val unchecked = generation.diagnostics.filter { found -> found.code == CodegenCodes.SCHEMA_UNCHECKED }
    val isUnchecked = unchecked.any { found -> case.reported.any { keyword -> keyword in found.message } }
    return isUnchecked || generation is Generation.Refused
}

private suspend fun silent(case: KeywordCase, mediaType: MediaType): Map<String, JsonObject> {
    val places = case.placesIn(mediaType)
    return places.filter { [_, schema] -> !isReported(case.document(schema, mediaType).generation(), case) }
}

private suspend fun probes(mediaType: MediaType): Map<String, KeywordProbe> {
    val all = cases.flatMap { case ->
        silent(case, mediaType).map { [place, schema] -> KeywordProbe(case = case, place = place, schema = schema) }
    }
    return all.withIndex().associate { [index, probe] -> "Probe$index" to probe }
}

private fun written(broken: String, mediaType: MediaType): String {
    if (mediaType == MediaType.Json) return broken
    return FormText.of(Json.parseToJsonElement(broken).jsonObject, mediaType)
}

private val mediaTypes: List<MediaType> = listOf(
    MediaType.Json,
    MediaType.FormUrlEncoded,
    MediaType.parse("multipart/form-data; boundary=b"),
)

class SchemaCoverageTest : FunSpec({
    mediaTypes.forEach { mediaType ->
        test("every keyword is checked by the server or reported by the generator in ${mediaType.essence}") {
            val probes = probes(mediaType)
            val schemas = probes.mapValues { [_, probe] -> probe.schema.toString() }
            val components = probes.values.associate { probe -> probe.case.component }
            val document = BodyDocument(schemas + components, mediaType.essence)

            ServedBodies.of(document.generation()) { served ->
                probes.forEach { [name, probe] ->
                    val broken = probe.case.broken(probe.place)
                    val text = written(broken, mediaType)
                    val schema = document.schemaOf(name)
                    withClue("${probe.case.keyword} ${probe.place} $broken") {
                        schema.validate(Json.parseToJsonElement(broken)).isValid shouldBe false
                        served.at("named$name", mediaType).accepts(text) shouldBe false
                        served.at("inline$name", mediaType).accepts(text) shouldBe false
                    }
                }
            }
        }
    }

    test("every keyword of the catalogue has a case") {
        val covered = cases.map(KeywordCase::keyword).toSet()
        val known = SchemaKeywords.shapes + SchemaKeywords.limits + SchemaKeywords.conditions

        known - covered shouldBe uncompiled
    }

    test("every property of a schema is known to validate or to annotate") {
        propertiesOf(SchemaDefinition::class.java) - annotations shouldBe validating
    }
})
