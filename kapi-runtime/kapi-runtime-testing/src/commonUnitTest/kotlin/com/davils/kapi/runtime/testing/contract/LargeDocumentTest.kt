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

package com.davils.kapi.runtime.testing.contract

import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.testing.fixture.documentOf
import com.davils.kapi.runtime.testing.mock.MockApi
import com.davils.kapi.runtime.testing.mock.mockApi
import com.davils.kapi.spec.schema.SchemaLimitsBuilder
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.get

private const val OK: Int = 200

private const val PATH: String = "/record"

private const val MORE_THAN_DEFAULT: Int = 65

private const val MORE_THAN_CEILING: Int = 1100

private const val INVALID: String = "body-invalid"

private fun documentWith(components: Int): String {
    val properties = (0..<components).joinToString { index ->
        $$"""f$$index: { $ref: "#/components/schemas/F$$index" }"""
    }
    val schemas = (0..<components).joinToString { index -> "F$index: { type: string }" }
    return $$"""
        |openapi: 3.1.0
        |info: { title: Large, version: 1.0.0 }
        |paths:
        |  $$PATH:
        |    get:
        |      responses:
        |        "200":
        |          description: Fine
        |          content:
        |            application/json:
        |              schema: { type: object, properties: { $$properties } }
        |components:
        |  schemas: { $$schemas }
    """.trimMargin()
}

private suspend fun codesOf(components: Int, body: String, limits: SchemaLimitsBuilder.() -> Unit = {}): List<String> {
    val api: MockApi = mockApi { get(PATH) { respondText(OK, body, MediaType.Json) } }
    api.httpClient().use { http -> http.get("https://api.example.com$PATH") }
    val check = contractCheck(documentOf(documentWith(components))) { limits(limits) }
    val codes = check.check(api.exchanges).codes
    return codes.map { code -> code.value.substringAfterLast('.') }
}

class LargeDocumentTest : FunSpec({
    test("a document with more schemas than a compilation may read documents is checked") {
        listOf(MORE_THAN_DEFAULT, MORE_THAN_CEILING).forEach { components ->
            withClue("$components components") {
                codesOf(components, "{}") shouldBe emptyList()
                codesOf(components, """{"f0": 1}""") shouldBe listOf(INVALID)
            }
        }
    }

    test("the limit of subschemas still holds") {
        val codes = codesOf(components = 3, body = "{}") { maximumSubschemas = 2 }
        codes shouldBe listOf("schema-invalid")
    }
})
