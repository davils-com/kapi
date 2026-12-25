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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.fixture.responses
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.textOf
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val WHOLE: String = "describes the whole event and needs the property data"

private const val TEXT: String = "data: {type: string}"

private const val REF: String = $$"$ref: '#/components/schemas/"

private val accepted: List<String> = listOf(
    "{type: object, properties: {$TEXT}}",
    "{type: object, properties: {$TEXT, event: {type: string, enum: [a]}, id: {type: string, format: date-time}}}",
    "{type: object, properties: {data: {type: string, format: byte}, retry: {type: integer, format: int32}}}",
    "{type: object, properties: {$TEXT, retry: {type: string, x-kapi-type: kotlin.Long}}}",
    "{${REF}Event'}",
)

private val refused: Map<String, List<String>> = mapOf(
    "true" to listOf(WHOLE),
    "{type: string}" to listOf(WHOLE),
    "{type: object, properties: {event: {type: string}}}" to listOf(WHOLE),
    "{type: object, properties: {$TEXT, name: {type: string}}}" to
        listOf("the property \"name\" of a server-sent event, which has no such field"),
    "{type: object, properties: {$TEXT, id: {type: integer}}}" to
        listOf("the field \"id\" of a server-sent event unless it has the type string"),
    "{type: object, properties: {data: {type: object, additionalProperties: {type: string}}}}" to
        listOf("the field \"data\" of a server-sent event unless it has the type string"),
    "{type: object, properties: {data: {type: array, items: {type: string}}}}" to
        listOf("the field \"data\" of a server-sent event unless it has the type string"),
    "{type: object, properties: {$TEXT, retry: {type: number}}}" to
        listOf("the field \"retry\" of a server-sent event unless it has the type integer"),
    "{type: object, properties: {$TEXT, retry: {type: array, items: {type: integer}}}}" to
        listOf("the field \"retry\" of a server-sent event unless it has the type integer"),
    "{${REF}Loop'}" to listOf(WHOLE),
    "{anyOf: [{${REF}Event'}, {${REF}Bare'}]}" to listOf(WHOLE),
)

private const val LOOP: String = "Loop: {oneOf: [{${REF}Loop'}, {${REF}Event'}, {${REF}Bare'}]}"

private val components: List<String> = listOf(
    "Event: {type: object, required: [data], properties: {$TEXT}}",
    "Bare: {type: object, required: [id], properties: {id: {type: string}}}",
)

private suspend fun generated(schema: String): Generation {
    val answer = responses("'200': {description: ok, content: {text/event-stream: {itemSchema: $schema}}}")
    val loop = listOf(LOOP).filter { "Loop" in schema }
    val lines = textOf(answer + schemas(components + loop))
    val text = lines.replace(oldValue = "openapi: 3.1.0", newValue = "openapi: 3.2.0")
    val reading = OpenApi.reader().read(Source.Text(text, DocumentUri("file:///specs/petstore.yaml")))
    val read = reading.shouldBeInstanceOf<Reading.Read>()
    val generator = generator { artifacts = setOf(Artifact.Models, Artifact.Client) }
    return generator.generate(read.document, read.sources)
}

class EventPlannerTest : FunSpec({
    context("the schema of a whole server-sent event") {
        accepted.forEach { schema ->
            test("is taken when every property is a field of an event: $schema") {
                val generation = generated(schema)

                generation.shouldBeInstanceOf<Generation.Generated>()
            }
        }

        refused.forEach { [schema, problems] ->
            test("is refused when an event cannot carry it: $schema") {
                val found = generated(schema).diagnostics.filter { diagnostic ->
                    diagnostic.code == CodegenCodes.OPERATION_UNSUPPORTED
                }
                val unexpected = found.filterNot { diagnostic -> problems.any(diagnostic.message::contains) }

                found.size shouldBe problems.size
                unexpected.shouldBeEmpty()
            }
        }
    }
})
