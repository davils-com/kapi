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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.document
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.readingWith
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val NOTE: String = "note: {type: string"

private const val ORDER: String = "order.yaml"

private const val PLAIN: String = "{type: object, properties: {$NOTE}}}"

private const val NULLABLE: String = "{type: object, properties: {$NOTE, x-nullable: true}}}"

private const val NULLABLE_ADDED: String = "openapi.compatibility.nullable-added"

private const val PATHS: String =
    $$"paths: {/orders: {get: {responses: {'200': {description: OK, schema: {$ref: order.yaml}}}}}}"

private const val CONTENT: String =
    $$"paths: {/orders: {get: {responses: {'200': {description: OK, content: {a/b: {schema: {$ref: order.yaml}}}}}}}}"

private suspend fun swagger(vararg files: Pair<String, String>): Reading =
    readingWith(documentsOf(*files), listOf(SWAGGER) + head31.drop(1) + PATHS)

private fun documentsOf(vararg files: Pair<String, String>): Map<DocumentUri, String> {
    val named = files.map { [name, text] -> DocumentUri("memory:/api/$name") to text + "\n" }
    return named.toMap()
}

private fun Reading.compared(candidate: Reading): List<String> {
    val comparison = OpenApi.compare(baseline = document(), candidate = candidate.document())
    return comparison.changes.map { change -> change.code.value }
}

class SchemaPartsTest : FunSpec({
    context("a schema in a file of its own that a Swagger 2.0 document refers to") {
        test("is read as a schema of Swagger 2.0") {
            val before = swagger(ORDER to PLAIN)
            val after = swagger(ORDER to NULLABLE)

            after.codes() shouldBe listOf(DiagnosticCodes.VERSION_UPGRADED)
            before.compared(after) shouldBe listOf(NULLABLE_ADDED)
        }

        test("may refer to further files and to its own definitions") {
            val order = ORDER to $$"{properties: {a: {$ref: 'part.yaml#/definitions/A'}}}"
            val bound = "B: {type: integer, maximum: 5, exclusiveMaximum: true"
            val part = $$"{definitions: {A: {properties: {b: {$ref: '#/definitions/B'}}}, $$bound"
            val before = swagger(order, "part.yaml" to "$part}}}")
            val after = swagger(order, "part.yaml" to "$part, x-nullable: true}}}")

            after.codes() shouldBe listOf(DiagnosticCodes.VERSION_UPGRADED)
            before.compared(after) shouldBe listOf(NULLABLE_ADDED)
        }
    }

    context("a schema in a file of its own that a document of OpenAPI 3.1 refers to") {
        test("keeps the extension as it was written") {
            val reading = { text: String -> documentsOf(ORDER to text) }
            val before = readingWith(reading(PLAIN), head31 + CONTENT)
            val after = readingWith(reading(NULLABLE), head31 + CONTENT)

            before.compared(after) shouldBe emptyList()
        }
    }
})
