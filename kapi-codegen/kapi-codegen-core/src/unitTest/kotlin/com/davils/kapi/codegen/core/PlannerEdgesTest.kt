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

import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.textOf
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val PAGE: String = "content: {application/json: {schema: {type: object, " +
    "properties: {items: {type: array, items: {type: string}}, next: {type: string}}}}}"

private const val TEXT: String = "{type: string}"

private const val NONE: String = "responses: {'204': {description: ok}}"

private const val GET: String = "/pets: {get: {operationId: a"

private const val POST: String = "/pets: {post: {operationId: a"

private const val GET_AT: String = "@/paths/~1pets/get"

private const val UPLOAD_STREAM: String = "codegen.extension.value@/paths/~1pets/post/requestBody/" +
    "content/application~1octet-stream/x-kapi-stream"

private const val FORM: String = "multipart/form-data"

private const val FORM_AT: String = "@/paths/~1pets/post/requestBody/content/multipart~1form-data"

private const val DEPENDENT: String = "{type: object, properties: {a: {type: string}, b: {type: string}, " +
    "id: {type: string, readOnly: true}}, dependentRequired: {a: [b, id], id: [b]}}"

private const val BYTES: String = "application/octet-stream"

private const val BYTES_AT: String = "@/paths/~1pets/post/requestBody/content/application~1octet-stream"

private const val UNCHECKED_BYTES: String = "codegen.schema.unchecked$BYTES_AT/schema"

private const val UNPAGED: String = "codegen.pagination.invalid$GET_AT"

private const val INNER: String = "#/components/schemas/Pet/properties/name"

private const val PAGINATION: String = "codegen.extension.value$GET_AT/x-kapi-pagination"

private val cases: Map<String, Pair<List<String>, List<String>>> = mapOf(
    "a pagination whose style is no text" to (
        paths("$GET, x-kapi-pagination: {style: 7}, responses: {'200': {description: ok, $PAGE}}}}") to
            listOf(PAGINATION)
        ),
    "a pagination of a style nobody knows" to (
        paths("$GET, x-kapi-pagination: {style: odd}, responses: {'200': {description: ok, $PAGE}}}}") to
            listOf(PAGINATION)
        ),
    "a pagination of an operation that answers no page" to (
        paths("$GET, x-kapi-pagination: {style: cursor}, $NONE}}") to
            listOf(UNPAGED, UNPAGED)
        ),
    "a cursor pagination with its parameter, items and next" to (
        paths(
            "$GET, x-kapi-pagination: {style: cursor, parameter: c, items: items, next: next}, " +
                "parameters: [{name: c, in: query, schema: {type: string}}], " +
                "responses: {'200': {description: ok, $PAGE}}}}",
        ) to emptyList()
        ),
    "an extension on a header where it means nothing" to (
        paths(
            "$GET, responses: {'200': {description: ok, headers: {Content-Type: {schema: {type: string}}, " +
                "X-Skip: {x-kapi-ignore: false, schema: {type: string}}}}}}}",
        ) to listOf("codegen.extension.site$GET_AT/responses/200/headers/X-Skip/x-kapi-ignore")
        ),
    "a tri-state that is no flag" to (
        paths(
            "$POST, x-kapi-tri-state: 7, requestBody: {content: {application/json: {schema: {type: object, " +
                "properties: {a: {type: string}}}}}}, $NONE}}",
        ) to listOf("codegen.extension.value@/paths/~1pets/post/x-kapi-tri-state")
        ),
    "a tri-state on a body that is no object" to (
        paths("$POST, x-kapi-tri-state: true, requestBody: {content: {application/json: {schema: $TEXT}}}, $NONE}}") to
            listOf("codegen.operation.unsupported@/paths/~1pets/post")
        ),
    "a path and a cookie parameter in their default styles" to (
        paths(
            "/pets/{id}: {get: {operationId: a, parameters: [{name: id, in: path, required: true, " +
                "schema: {type: string}}, {name: s, in: cookie, schema: {type: string}}], $NONE}}",
        ) to emptyList()
        ),
    "a required query string of JSON" to (
        paths(
            "/pets: {query: {operationId: a, parameters: [{name: q, in: querystring, required: true, " +
                "content: {application/json: {schema: {type: string}}}}], $NONE}}",
        ) to emptyList()
        ),
    "a name that is no text" to (
        paths("$GET, x-kapi-name: 7, $NONE}}") to listOf("codegen.extension.value$GET_AT/x-kapi-name")
        ),
    "a pagination without a style" to (
        paths("$GET, x-kapi-pagination: {parameter: page}, responses: {'200': {description: ok, $PAGE}}}}") to
            listOf(PAGINATION)
        ),
    "a page pagination over a whole array with a narrow parameter" to (
        paths(
            "$GET, x-kapi-pagination: {style: page, parameter: page}, parameters: [{name: page, in: query, " +
                "schema: {type: integer, format: int32}}], responses: {'204': {description: none}, " +
                "'200': {description: ok, content: {application/json: {schema: {type: array, items: $TEXT}}}}}}}",
        ) to emptyList()
        ),
    "a stream of lines on a request body" to (
        paths(
            "$POST, requestBody: {content: {application/octet-stream: {x-kapi-stream: lines, " +
                "schema: {type: string, format: binary}}}}, $NONE}}",
        ) to listOf(UPLOAD_STREAM)
        ),
    "a response that streams bytes beside JSON" to (
        paths(
            "$GET, responses: {'200': {description: ok, content: {application/json: {schema: $TEXT}, " +
                "application/octet-stream: {x-kapi-stream: bytes, schema: {type: string, format: binary}}}}}}}",
        ) to listOf("codegen.media-type.omitted@/paths/~1pets/get/responses/200/content/application~1json")
        ),
    "a nullable query string that is required" to (
        paths(
            "/pets: {query: {operationId: a, parameters: [{name: q, in: querystring, required: true, " +
                "content: {application/json: {schema: {type: [string, 'null']}}}}], $NONE}}",
        ) to emptyList()
        ),
    "an entity tag on an operation that changes" to (
        paths(
            "$POST, responses: {'200': {description: ok, headers: {ETag: {schema: $TEXT}}, " +
                "content: {application/json: {schema: $TEXT}}}}}}",
        ) to emptyList()
        ),
    "a map in the query that is not exploded" to (
        paths(
            "$GET, parameters: [{name: m, in: query, explode: false, schema: {type: object, " +
                "additionalProperties: $TEXT}}], $NONE}}",
        ) to emptyList()
        ),
    "a response of server-sent events only" to (
        paths(
            "$GET, responses: {'200': {description: ok, content: {text/event-stream: {schema: $TEXT}}}}}}",
        ) to emptyList()
        ),
    "a property that refers into another schema" to (
        models($$"Owner: {type: object, properties: {name: {$ref: '#/components/schemas/Pet/properties/name'}}}") to
            listOf("codegen.reference.unsupported@/components/schemas/Owner/properties/name")
        ),
    "a union with a member that refers into another schema" to (
        models($$"Tag: {oneOf: [{$ref: '#/components/schemas/Pet/properties/name'}, {type: integer}]}") to
            listOf(
                "codegen.schema.unsupported@/components/schemas/Tag/oneOf/0",
                "codegen.schema.unsupported@/components/schemas/Tag/oneOf/1",
            )
        ),
    "a composition with a member that refers into another schema" to (
        models($$"Named: {allOf: [{$ref: '#/components/schemas/Pet/properties/name'}]}") to
            listOf("codegen.schema.unsupported@/components/schemas/Named/allOf/0")
        ),
    "a page whose first success has no body and whose key names no property" to (
        paths(
            "$GET, x-kapi-pagination: {style: cursor, parameter: c, next: missing}, " +
                "parameters: [{name: c, in: query, schema: $TEXT}], " +
                "responses: {'200': {description: ok}, '201': {description: ok, $PAGE}}}}",
        ) to listOf(UNPAGED)
        ),
    "a page that a later success carries" to (
        paths(
            "$GET, x-kapi-pagination: {style: cursor, parameter: c, next: next}, " +
                "parameters: [{name: c, in: query, schema: $TEXT}], " +
                "responses: {'200': {description: ok}, '201': {description: ok, $PAGE}}}}",
        ) to emptyList()
        ),
    "a form whose dependentRequired names a property that is only read" to (
        paths("$POST, requestBody: {required: true, content: {$FORM: {schema: $DEPENDENT}}}, $NONE}}") to
            listOf("codegen.schema.unchecked$FORM_AT/schema")
        ),
    "a form of anything" to (
        paths("$POST, requestBody: {required: true, content: {$FORM: {schema: true}}}, $NONE}}") to
            listOf("codegen.operation.unsupported$FORM_AT")
        ),
    "a body of bytes that is a number" to (
        paths("$POST, requestBody: {content: {$BYTES: {schema: {type: integer}}}}, $NONE}}") to
            listOf(UNCHECKED_BYTES)
        ),
    "a body of bytes without a type" to (
        paths("$POST, requestBody: {content: {$BYTES: {schema: {maxLength: 3}}}}, $NONE}}") to emptyList()
        ),
    "a body of bytes that refers to anything" to (
        paths($$"$$POST, requestBody: {content: {$$BYTES: {schema: {$ref: '#/components/schemas/Any'}}}}, $$NONE}}") +
            schemas(listOf("Any: true")) to listOf(UNCHECKED_BYTES)
        ),
    "a body of bytes that refers into another schema" to (
        paths($$"$$POST, requestBody: {content: {$$BYTES: {schema: {$ref: '$$INNER'}}}}, $$NONE}}") +
            schemas(listOf("Pet: {type: object, properties: {name: {type: string}}}")) to
            listOf(UNCHECKED_BYTES)
        ),
    "a dependentRequired whose trigger is no property" to (
        models("Owner: {type: object, properties: {a: $TEXT}, dependentRequired: {b: [a]}}") to
            listOf("codegen.schema.unsupported@/components/schemas/Owner")
        ),
    "additional properties with a schema beside a member of a composition" to (
        models(
            $$"Owner: {allOf: [{$ref: '#/components/schemas/Pet'}, " +
                "{type: object, required: [name], additionalProperties: $TEXT}]}",
        ) to listOf("codegen.schema.unsupported@/components/schemas/Owner/allOf/1")
        ),
    "an enumeration of the format int32 with a number that is too large" to (
        models("Size: {type: integer, format: int32, enum: [1, 3000000000]}") to
            listOf("codegen.schema.unsupported@/components/schemas/Size")
        ),
    "an enumeration of the format int32 with a number that is too small" to (
        models("Size: {type: integer, format: int32, enum: [-3000000000, 1]}") to
            listOf("codegen.schema.unsupported@/components/schemas/Size")
        ),
    "a body that is a map" to (
        paths(
            "$POST, requestBody: {content: {application/json: {schema: {type: object, " +
                "additionalProperties: {type: string}}}}}, $NONE}}",
        ) to emptyList()
        ),
)

private fun models(declared: String): List<String> =
    paths("$GET, $NONE}}") + schemas(listOf("Pet: {type: object, properties: {name: {type: string}}}", declared))

class PlannerEdgesTest : FunSpec({
    context("an operation at the edge of what the generator supports") {
        cases.forEach { [name, case] ->
            val [lines, expected] = case

            test("with $name is generated or refused with every finding where it is") {
                val text = textOf(lines).replace(oldValue = "openapi: 3.1.0", newValue = "openapi: 3.2.0")
                val reading = OpenApi.reader().read(Source.Text(text, DocumentUri("file:///specs/petstore.yaml")))
                val read = reading.shouldBeInstanceOf<Reading.Read>()
                val generator = generator { artifacts = setOf(Artifact.Models, Artifact.Client, Artifact.Server) }
                val found = generator.generate(read.document, read.sources).diagnostics.map { diagnostic ->
                    diagnostic.code.value + "@" + diagnostic.location?.run { pointer.text }
                }

                found shouldBe expected
            }
        }
    }
})
