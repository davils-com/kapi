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
import com.davils.kapi.runtime.testing.mock.RecordedExchange
import com.davils.kapi.runtime.testing.mock.RecordedRequest
import com.davils.kapi.runtime.testing.mock.RecordedResponse
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

private const val OK: Int = 200

private const val JSON: String = "application/json"

private const val LINES: String = "application/x-ndjson"

private const val BODY_INVALID: String = "body-invalid"

private const val MALFORMED: String = "body-malformed"

private const val PLAIN: String = "/plain"

private const val USERS: String = "/users"

private const val COMPLETE: String = """{"id": 1, "name": "a", "secret": "s"}"""

private fun documentIn(version: String): String = $$"""
    |openapi: $$version
    |info: { title: Directions, version: 1.0.0 }
    |paths:
    |  /users:
    |    post:
    |      requestBody: { content: { application/json: { schema: { $ref: "#/components/schemas/User" } } } }
    |      responses:
    |        "200":
    |          description: Fine
    |          content: { application/json: { schema: { $ref: "#/components/schemas/User" } } }
    |  /plain:
    |    post:
    |      requestBody: { content: &any { application/json: {}, application/x-ndjson: {} } }
    |      responses:
    |        "200": { description: Fine, content: *any }
    |components:
    |  schemas:
    |    User:
    |      allOf:
    |        - type: object
    |          properties:
    |            id: { type: integer, readOnly: true }
    |            name: { type: string }
    |            secret: { $ref: "#/components/schemas/Secret" }
    |        - required: [id, name, secret]
    |    Secret: { type: string, writeOnly: true }
""".trimMargin()

private suspend fun codesOf(
    path: String,
    request: ByteString,
    response: ByteString,
    type: String = JSON,
    version: String = "3.1.0",
): List<String> {
    val headers = headersOf(name = "Content-Type", value = type)
    val exchange = RecordedExchange(
        request = RecordedRequest(
            method = "POST",
            url = Url("https://api.example.com$path"),
            headers = headers,
            body = request,
        ),
        response = RecordedResponse(OK, headers, response),
        route = null,
    )
    val report = contractCheck(documentOf(documentIn(version))).check(exchange)
    return report.findings.map { finding -> "${finding.side} ${finding.code.value.substringAfterLast('.')}" }
}

class BodyDirectionTest : FunSpec({
    listOf("3.0.3", "3.1.0").forEach { version ->
        test("a required property counts only in its direction in $version") {
            val written = """{"name": "a", "secret": "s"}""".encodeToByteString()
            val read = """{"id": 1, "name": "a"}""".encodeToByteString()
            val complete = COMPLETE.encodeToByteString()

            codesOf(path = USERS, request = written, response = read, version = version) shouldBe emptyList()
            codesOf(path = USERS, request = complete, response = complete, version = version) shouldBe emptyList()
            codesOf(path = USERS, request = read, response = written, version = version) shouldBe
                listOf("Request $BODY_INVALID", "Response $BODY_INVALID")
        }
    }

    test("a body that is no JSON is malformed without a schema too") {
        val invalidText = ByteString('"'.code.toByte(), -1, '"'.code.toByte())
        val bodies = listOf("{oops", "oops", "[01]").map(String::encodeToByteString) + invalidText
        bodies.forEach { body ->
            withClue(body.toString()) {
                val expected = listOf("Request $MALFORMED", "Response $MALFORMED")
                codesOf(PLAIN, body, body) shouldBe expected
                codesOf(path = PLAIN, request = body, response = body, type = LINES) shouldBe expected
            }
        }
        val valid = """[null, true, -1.5e3, "a"]""".encodeToByteString()
        codesOf(PLAIN, valid, valid) shouldBe emptyList()
        codesOf(path = PLAIN, request = valid, response = valid, type = LINES) shouldBe emptyList()
    }
})
