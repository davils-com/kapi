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

import com.davils.kapi.runtime.testing.fixture.documentOf
import com.davils.kapi.runtime.testing.mock.mockApi
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.get

private const val HOST: String = "https://api.example.com"

private const val OK: Int = 200

private const val INVALID: String = "parameter-invalid"

private const val SCHEMAS: String =
    $$"""
        |openapi: 3.2.0
        |info:
        |  title: Schemas
        |  version: 1.0.0
        |paths:
        |  /values:
        |    get:
        |      parameters:
        |        - name: level
        |          in: query
        |          allowEmptyValue: true
        |          schema: { enum: [null, "none", 1, true] }
        |        - name: pair
        |          in: query
        |          explode: false
        |          schema: { enum: [[a, b]] }
        |        - name: fixed
        |          in: query
        |          explode: false
        |          schema: { const: { k: v } }
        |        - name: any
        |          in: query
        |          schema: true
        |        - name: none
        |          in: query
        |          schema: false
        |        - name: id
        |          in: query
        |          schema:
        |            anyOf:
        |              - allOf: [{ $ref: "#/components/schemas/Id" }, { minimum: 10 }]
        |              - allOf: [{ $ref: "#/components/schemas/Id" }, { maximum: 0 }]
        |        - name: both
        |          in: query
        |          schema: { type: integer, allOf: [{ type: string }] }
        |      responses:
        |        "200":
        |          description: Fine
        |  /open:
        |    get:
        |      parameters:
        |        - name: rest
        |          in: query
        |          schema: { type: object, properties: { page: { type: integer } }, additionalProperties: true }
        |      responses:
        |        "200":
        |          description: Fine
        |  /closed:
        |    get:
        |      parameters:
        |        - name: rest
        |          in: query
        |          schema: { type: object, properties: { page: { type: integer } }, additionalProperties: false }
        |      responses:
        |        "200":
        |          description: Fine
        |  /form:
        |    get:
        |      parameters:
        |        - name: fields
        |          in: querystring
        |          content:
        |            application/x-www-form-urlencoded:
        |              schema: { type: object, additionalProperties: { type: array, items: { type: integer } } }
        |      responses:
        |        "200":
        |          description: Fine
        |  /content:
        |    get:
        |      parameters:
        |        - name: packed
        |          in: query
        |          content:
        |            application/x-www-form-urlencoded:
        |              schema: { type: object, properties: { a: { type: integer } } }
        |        - name: free
        |          in: query
        |          content:
        |            text/plain: {}
        |      responses:
        |        "200":
        |          description: Fine
        |components:
        |  schemas:
        |    Id: { type: integer }
    """.trimMargin()

private suspend fun findingsOf(vararg paths: String): List<Pair<String, String>> {
    val api = mockApi {
        listOf("/values", "/open", "/closed", "/form", "/content").forEach { path ->
            get(path) { respond(status = OK) }
        }
    }
    api.httpClient().use { http -> paths.forEach { path -> http.get(HOST + path) } }
    val report = contractCheck(documentOf(SCHEMAS)).check(api.exchanges)
    return report.findings.map { finding -> finding.subject to finding.code.value.substringAfterLast('.') }
}

class ParameterSchemasTest : FunSpec({
    test("a schema without a type gives its values the types it enumerates") {
        val conforming = findingsOf(
            "/values?level=",
            "/values?level=none",
            "/values?level=1",
            "/values?level=true",
            "/values?pair=a,b",
            "/values?fixed=k,v",
        )

        conforming shouldBe emptyList()
        findingsOf("/values?level=2", "/values?pair=a,c", "/values?fixed=k,w") shouldBe listOf(
            "query parameter level" to INVALID,
            "query parameter pair" to INVALID,
            "query parameter fixed" to INVALID,
        )
    }

    test("a schema that is a flag admits everything or nothing") {
        findingsOf("/values?any=1", "/values?none=1") shouldBe listOf("query parameter none" to INVALID)
    }

    test("a schema that several branches refer to types the value in each of them") {
        findingsOf("/values?id=12", "/values?id=-3") shouldBe emptyList()
        findingsOf("/values?id=5").toSet() shouldBe setOf("query parameter id" to INVALID)
    }

    test("a schema whose parts contradict each other admits no value") {
        findingsOf("/values?both=1", "/values?both=a") shouldBe List(2) { "query parameter both" to INVALID }
    }

    test("an object takes the query parameters no other one declares only when its schema is open") {
        findingsOf("/open?page=1&other=x", "/closed?page=1&other=x") shouldBe emptyList()
        findingsOf("/open?page=x", "/closed?page=x&other=1") shouldBe List(2) { "query parameter rest" to INVALID }
    }

    test("a field of a form is a list when its schema is one") {
        findingsOf("/form?a=1&b=2&b=3") shouldBe emptyList()
        findingsOf("/form?a=1&b=2&b=x") shouldBe listOf("querystring parameter fields" to INVALID)
    }

    test("a parameter with content is read as its media type says") {
        findingsOf("/content?packed=a%3D1&free=anything") shouldBe emptyList()
        findingsOf("/content?packed=a%3Dx", "/content?packed=a%3D%25zz") shouldBe
            List(2) { "query parameter packed" to INVALID }
    }
})
