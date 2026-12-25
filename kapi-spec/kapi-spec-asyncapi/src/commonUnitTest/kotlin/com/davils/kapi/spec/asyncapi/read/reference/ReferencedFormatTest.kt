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

package com.davils.kapi.spec.asyncapi.read.reference

import com.davils.kapi.spec.asyncapi.AsyncApi
import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kapi.spec.asyncapi.Reading
import com.davils.kapi.spec.asyncapi.StructureCheck
import com.davils.kapi.spec.asyncapi.fixture.codes
import com.davils.kapi.spec.asyncapi.fixture.readable
import com.davils.kapi.spec.asyncapi.fixture.readingOf
import com.davils.kapi.spec.asyncapi.fixture.yamlOf
import com.davils.kapi.spec.asyncapi.model.schema.Schema
import com.davils.kapi.spec.asyncapi.model.schema.SchemaFormat
import com.davils.kapi.spec.asyncapi.testing.MemoryResolver
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kore.core.validation.violation.Severity
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val OPEN_API: String = "application/vnd.oai.openapi;version=3.0.0"

private const val COMPONENTS: String = "components:"

private const val SCHEMAS: String = "  schemas:"

private const val TO_ANIMAL: String = $$"{$ref: 'shelter.yaml#/components/schemas/Animal'}"

private const val CHIP: String = "chip: {type: string, nullable: true}"

private val shelter: DocumentUri = DocumentUri("memory:/api/shelter.yaml")

private fun shelterOf(chip: String): String = yamlOf(
    COMPONENTS,
    SCHEMAS,
    $$"    Animal: {type: object, properties: {name: {$ref: '#/components/schemas/Name'}, $$chip}}",
    $$"    Name: {$ref: '#/components/schemas/Text'}",
    "    Text: {type: string, nullable: true}",
)

private fun payload(schema: String): List<String> = listOf(
    "channels:",
    "  intake:",
    "    address: intake",
    "    messages:",
    "      arrived: {payload: {schemaFormat: '$OPEN_API', schema: $schema}}",
    "operations:",
    "  take:",
    "    action: receive",
    $$"    channel: {$ref: '#/channels/intake'}",
    $$"    messages: [{$ref: '#/channels/intake/messages/arrived'}]",
)

private suspend fun shelterReading(chip: String = CHIP): Reading {
    val lines = payload("{type: object, properties: {animal: $TO_ANIMAL}}")
    return readingOf(lines.joinToString("\n")) {
        resolver = MemoryResolver(mapOf(shelter to shelterOf(chip)))
        structure = StructureCheck.Reader
    }
}

class ReferencedFormatTest : FunSpec({
    test("the target of a reference has the format of the schema that refers to it, through a chain as well") {
        val reading = shelterReading()
        val targets = reading.readable().targets
        val schemas = targets.values.filterIsInstance<Schema>()

        reading.diagnostics.shouldBeEmpty()
        schemas.map(Schema::format) shouldBe List(size = 3) { SchemaFormat.OpenApi }
    }

    test("the comparison sees that a nullable behind a reference is gone") {
        val baseline = shelterReading().readable()
        val candidate = shelterReading("chip: {type: string}").readable()
        val comparison = AsyncApi.compare(baseline = baseline, candidate = candidate)
        val codes = comparison.changes.map { change -> change.code.value }

        codes shouldBe listOf("asyncapi.compatibility.nullable-removed")
    }

    test("a schema that is read in two formats is a warning at the second reference") {
        val component = listOf(COMPONENTS, SCHEMAS, "    Animal: {type: string, nullable: true}")
        val other = listOf(COMPONENTS, SCHEMAS, "    Other: {properties: {animal: $TO_ANIMAL}}")
        val toComponent = payload($$"{$ref: '#/components/schemas/Animal'}")

        listOf(toComponent + component, payload("{oneOf: [$TO_ANIMAL]}") + other).forEach { lines ->
            val reading = readingOf(lines.joinToString("\n")) {
                resolver = MemoryResolver(mapOf(shelter to shelterOf(CHIP)))
                structure = StructureCheck.Reader
            }

            reading.codes().toSet() shouldBe setOf(DiagnosticCodes.SCHEMA_FORMAT_MIXED)
            reading.diagnostics.all { diagnostic -> diagnostic.severity == Severity.Warning } shouldBe true
        }
    }

    test("a target with a format of its own is read in that one") {
        val animal = "    Animal: {schemaFormat: 'application/schema+json;version=draft-07', schema: {type: string}}"
        val toAnimal = payload($$"{$ref: '#/components/schemas/Animal'}")
        val reading = readingOf(toAnimal + listOf(COMPONENTS, SCHEMAS, animal))

        reading.codes().shouldBeEmpty()
    }
})
