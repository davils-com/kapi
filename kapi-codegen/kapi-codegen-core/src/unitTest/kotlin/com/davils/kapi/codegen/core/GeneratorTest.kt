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

package com.davils.kapi.codegen.core

import com.davils.kapi.codegen.core.fixture.API
import com.davils.kapi.codegen.core.fixture.MARKED
import com.davils.kapi.codegen.core.fixture.OK
import com.davils.kapi.codegen.core.fixture.PACKAGE
import com.davils.kapi.codegen.core.fixture.UNMATCHED
import com.davils.kapi.codegen.core.fixture.answering
import com.davils.kapi.codegen.core.fixture.clientGenerationOf
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.documentGenerationOf
import com.davils.kapi.codegen.core.fixture.generationOf
import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.fixture.get
import com.davils.kapi.codegen.core.fixture.mockGenerationOf
import com.davils.kapi.codegen.core.fixture.offered
import com.davils.kapi.codegen.core.fixture.operation
import com.davils.kapi.codegen.core.fixture.parameters
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.pet
import com.davils.kapi.codegen.core.fixture.read
import com.davils.kapi.codegen.core.fixture.responses
import com.davils.kapi.codegen.core.fixture.schema
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.toolGenerationOf
import com.davils.kapi.codegen.core.options.Visibility
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.toHexString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val DIGEST: String = "sha256:"

private const val DIGEST_LENGTH: Int = 71

private const val PAGED: String = "x-kapi-pagination: {style: page, parameter: position}"

private const val POSITION: String = "parameters: [{name: position, in: query, schema: {type: integer}}]"

private const val TEXT_ANSWER: String =
    "responses: {'200': {description: ok, content: {application/json: {schema: {type: string}}}}}"

private const val URL: String = $$"$request.body#/url"

private const val DYNAMIC_BODY: String =
    $$"requestBody: {content: {application/json: {schema: {$dynamicRef: '#node', $dynamicAnchor: node}}}}"

private const val SECRET: String = "{type: string, x-kapi-sensitive: true}"

private val many: String = List(20_000) { index -> index }.joinToString()

private val examples: Map<Any, List<String>> = mapOf(
    CodegenCodes.EXTENSION_UNKNOWN to operation("x-kapi-retries: 3"),
    CodegenCodes.EXTENSION_SITE to schema("x-kapi-idempotent: true"),
    CodegenCodes.EXTENSION_VALUE to operation("x-kapi-timeout: soon"),
    CodegenCodes.NAME_COLLISION to schemas(listOf("pet:", "  type: string", "Pet:", "  type: string")),
    CodegenCodes.SCHEMA_UNSUPPORTED to schema("allOf:", "  - type: string"),
    CodegenCodes.SCHEMA_UNCHECKED to schema("not: {maxLength: 3}"),
    CodegenCodes.REFERENCE_UNSUPPORTED to schemas(
        listOf("Pet:", "  type: object", "  properties:", "    name:", "      type: string") +
            listOf("Tag:", $$"  $ref: '#/components/schemas/Pet/properties/name'"),
    ),
    CodegenCodes.ENUM_VALUES to schema("enum: [a, 1]"),
    CodegenCodes.PROPERTY_IGNORED to schemas(
        listOf("Pet:", "  type: object", "  required: [name]", "  properties:", "    name:", "      type: string") +
            listOf("      x-kapi-ignore: true"),
    ),
    CodegenCodes.OPERATION_UNSUPPORTED to parameters("name: filter, in: query, schema: {type: object}"),
    CodegenCodes.EXTENSION_PENDING to get("x-kapi-pagination: {style: link}"),
    CodegenCodes.PARAMETER_RESERVED_HEADER to
        parameters("name: Accept, in: header, schema: {type: string}"),
    CodegenCodes.PAGINATION_INVALID to paths("/pets: {get: {$PAGED, $POSITION, $TEXT_ANSWER}}"),
    CodegenCodes.SAMPLE_UNAVAILABLE to schemas(pet("code: $UNMATCHED", required = "code")),
    CodegenCodes.MOCK_UNANSWERED to
        responses("'200': {description: ok, content: {application/json: {schema: $UNMATCHED}}}"),
    CodegenCodes.XML_UNSUPPORTED to
        responses("'200': {description: ok, content: {application/xml: {schema: {type: string}}}}"),
    CodegenCodes.CRITICALITY_MISSING to paths(
        "/pets: {get: {operationId: listPets, x-kapi-criticality: critical, responses: {'200': {description: ok}}}}",
        "/events: {get: {operationId: watch, responses: {'200': {description: ok, content: {text/event-stream: {}}}}}}",
    ),
    CodegenCodes.ROLE_UNENFORCED to get("security: [{key: [admin]}]") +
        listOf("components:", "  securitySchemes: {key: {type: apiKey, name: X-Api-Key, in: header}}"),
    CodegenCodes.SCHEMA_OMITTED to
        schemas(listOf("Pet: {type: object, additionalProperties: true, properties: {name: {type: string}}}")),
    CodegenCodes.MEDIA_TYPE_OMITTED to
        responses("'200': {description: ok, content: {application/json: {}, text/csv: {}}}"),
    CodegenCodes.PARAMETER_EMPTY_VALUE to
        parameters("name: verbose, in: query, allowEmptyValue: true, schema: {type: boolean}"),
    CodegenCodes.OPERATION_SERVER to get("servers: [{url: 'https://files.example.com'}]"),
    CodegenCodes.DOCUMENT_UNSUPPORTED to get("callbacks: {told: {'{$URL}': {post: {$DYNAMIC_BODY, $OK}}}}"),
    CodegenCodes.TOOL_UNSUPPORTED to offered(MARKED, answering("text/event-stream: {}")),
    CodegenCodes.TOOL_OMITTED to offered(OK),
    CodegenCodes.TOOL_DESCRIPTION to get("operationId: listPets", MARKED),
    CodegenCodes.TOOL_SENSITIVE to offered(MARKED, answering("application/json: {schema: $SECRET}")),
    CodegenCodes.TOOL_ARGUMENT to
        offered(MARKED, "parameters: [{name: page size, in: query, schema: {type: integer}}]", OK),
    CodegenCodes.TOOL_OUTPUT to offered(MARKED, answering("application/json: {schema: {enum: [$many]}}")),
)

private val tools: Set<Any> = setOf(
    CodegenCodes.TOOL_UNSUPPORTED,
    CodegenCodes.TOOL_OMITTED,
    CodegenCodes.TOOL_DESCRIPTION,
    CodegenCodes.TOOL_SENSITIVE,
    CodegenCodes.TOOL_ARGUMENT,
    CodegenCodes.TOOL_OUTPUT,
)

private val runs: Map<Any, suspend (List<String>) -> Generation> = buildMap {
    put(CodegenCodes.SAMPLE_UNAVAILABLE) { lines -> mockGenerationOf(lines) }
    put(CodegenCodes.MOCK_UNANSWERED) { lines -> mockGenerationOf(lines) }
    put(CodegenCodes.DOCUMENT_UNSUPPORTED) { lines -> documentGenerationOf(lines) }
    tools.forEach { code -> put(code) { lines -> toolGenerationOf(lines) } }
}

private suspend fun provoked(code: Any, lines: List<String>): Generation {
    val run = runs[code] ?: { all -> clientGenerationOf(all) }
    return run(lines)
}

class GeneratorTest : FunSpec({
    context("every code of the generator") {
        test("has a document that provokes it") {
            examples.keys.toList() shouldBe CodegenCodes.all
        }

        examples.forEach { [code, lines] ->
            test("$code is the one finding of its document") {
                provoked(code, lines).codes() shouldBe listOf(code)
            }
        }

        test("lives below kide.openapi.generator") {
            CodegenCodes.all.forEach { code -> code.value shouldStartWith "codegen." }
        }
    }

    context("a refused generation") {
        test("lists its findings in the order of the document") {
            val generation = generationOf(
                operation("x-kapi-retries: 3", "x-kapi-timeout: soon") + schema("x-kapi-idempotent: true"),
            )

            generation.codes() shouldBe listOf(
                CodegenCodes.EXTENSION_UNKNOWN,
                CodegenCodes.EXTENSION_VALUE,
                CodegenCodes.EXTENSION_SITE,
            )
        }
    }

    context("the provenance") {
        test("is a resource that names the api, the sources and the options without a path or a time") {
            val reading = read(schema())
            val generation = generator().generate(reading.document, reading.sources)
            val generated = generation.shouldBeInstanceOf<Generation.Generated>()
            val file = generated.files.single()
            val provenance = generated.provenance

            file.path shouldBe "META-INF/kapi/openapi/petstore.provenance.json"
            file.kind shouldBe GeneratedFileKind.Resource
            file.content shouldEndWith "}\n"
            file.content shouldNotContain "/work/"
            Json.decodeFromString(Provenance.serializer(), file.content) shouldBe provenance
            provenance.protocol shouldBe Provenance.PROTOCOL
            provenance.api shouldBe API
            provenance.packageName shouldBe PACKAGE
            val source = reading.sources.single()

            provenance.sources shouldBe listOf(
                Fingerprint(name = "petstore.yaml", digest = DIGEST + source.digest.toHexString()),
            )
            provenance.options shouldStartWith DIGEST
            provenance.options.length shouldBe DIGEST_LENGTH
            provenance.files shouldBe emptyList()
        }

        test("is not read from a record that lacks a field") {
            shouldThrow<SerializationException> {
                Json.decodeFromString(Provenance.serializer(), "{}")
            }
            shouldThrow<SerializationException> {
                Json.decodeFromString(Fingerprint.serializer(), "{}")
            }
        }

        test("is the same for the same document and options") {
            val reading = read(schema())

            generator().generate(reading.document, reading.sources) shouldBe
                generator().generate(reading.document, reading.sources)
        }

        test("changes its options digest with the options and has no sources without any") {
            val document = read(schema()).document
            val public = generator().generate(document)
            val internal = generator { visibility = Visibility.Internal }.generate(document)
            val first = public.shouldBeInstanceOf<Generation.Generated>().provenance
            val second = internal.shouldBeInstanceOf<Generation.Generated>().provenance

            first.sources shouldBe emptyList()
            second.options shouldNotBe first.options
        }
    }
})
