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
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.get
import io.ktor.client.request.header

private const val OK: Int = 200

private const val INVALID: String = "parameter-invalid"

private const val LIST: String = "/list"

private const val PARITY: String =
    $$"""
        |openapi: 3.2.0
        |info: { title: Parity, version: 1.0.0 }
        |paths:
        |  /list:
        |    get:
        |      parameters:
        |        - { name: limit, in: query, schema: { type: integer } }
        |        - { name: ids, in: query, explode: false, schema: { type: array, items: { type: integer } } }
        |        - { name: f, in: query, style: deepObject, explode: true, schema: { $ref: "#/components/schemas/Filter" } }
        |        - { name: count, in: query, schema: { allOf: [{ $ref: "#/components/schemas/Count" }] } }
        |        - { name: level, in: query, schema: { enum: [1, 2] } }
        |        - { name: fixed, in: query, schema: { const: true } }
        |        - { name: either, in: query, schema: { anyOf: [{ type: integer }, { type: boolean }] } }
        |        - { name: X-Ids, in: header, schema: { type: array, items: { allOf: [{ type: integer }] } } }
        |        - { name: tag, in: cookie, schema: { type: string, enum: ["a b"] } }
        |        - { name: raw, in: query, content: { application/json: {} } }
        |      responses: &fine
        |        "200":
        |          description: Fine
        |          headers:
        |            X-Total: { schema: { allOf: [{ $ref: "#/components/schemas/Count" }] } }
        |  /form:
        |    get:
        |      parameters:
        |        - name: q
        |          in: querystring
        |          content:
        |            application/x-www-form-urlencoded:
        |              schema:
        |                type: object
        |                required: [a]
        |                properties:
        |                  a: { type: integer }
        |                  b: { type: array, items: { type: integer } }
        |      responses: *fine
        |components:
        |  schemas:
        |    Count: { type: integer, minimum: 1 }
        |    Filter:
        |      allOf:
        |        - properties: { a: { type: integer, maximum: 5 } }
    """.trimMargin()

private suspend fun codesOf(target: String, headers: Map<String, String> = emptyMap(), total: String = "1"): String {
    val api = mockApi {
        listOf(LIST, "/form").forEach { path ->
            get(path) {
                header(key = "X-Total", value = total)
                respond(status = OK)
            }
        }
    }
    api.httpClient().use { http ->
        http.get("https://api.example.com$target") { headers.forEach { [name, value] -> header(name, value) } }
    }
    val report = contractCheck(documentOf(PARITY)).check(api.exchanges)
    return report.codes.distinct().joinToString { code -> code.value.substringAfterLast('.') }
}

class ServerParityTest : FunSpec({
    test("queries the server refuses are reported") {
        val texts = "limit=10&limit=abc limit=10&limit=11 ids=1&ids=abc ids=1%2C2 f[a]=1&f[a]=2 f[a]=9 " +
            "count=0 count=x level=3 fixed=false either=x raw={oops raw=oops"
        val refused = texts.split(' ')
        refused.forEach { query -> withClue(query) { codesOf("$LIST?$query") shouldBe INVALID } }
    }

    test("queries the server reads conform") {
        val texts = "limit=10 ids=1,2 f[a]=5 count=10 level=1 fixed=true either=1 either=true"
        val read = texts.split(' ')
        read.forEach { query -> withClue(query) { codesOf("$LIST?$query") shouldBe "" } }
    }

    test("headers and cookies are read as the server reads them") {
        codesOf(LIST, mapOf("X-Ids" to "1, 2", "Cookie" to "tag=a%20b")) shouldBe ""
        codesOf(LIST, mapOf("X-Ids" to "1, x")) shouldBe INVALID
        codesOf(LIST, mapOf("Cookie" to "tag=%zz")) shouldBe INVALID
        codesOf(LIST, total = "10") shouldBe ""
        codesOf(LIST, total = "0") shouldBe "header-invalid"
    }

    test("a query string that is a form is read by the properties of its schema") {
        codesOf("/form?a=1&b=2&b=3") shouldBe ""
        codesOf("/form?a=1&b=2") shouldBe ""
        listOf("a=x", "b=1", "a=1&b=x", "a=1&a=2").forEach { query ->
            withClue(query) { codesOf("/form?$query") shouldBe INVALID }
        }
    }
})
