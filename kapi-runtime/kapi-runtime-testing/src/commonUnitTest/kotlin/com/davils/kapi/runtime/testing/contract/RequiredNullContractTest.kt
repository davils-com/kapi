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

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.codec.codecs
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.testing.fixture.Entry
import com.davils.kapi.runtime.testing.fixture.documentOf
import com.davils.kapi.runtime.testing.mock.RecordedExchange
import com.davils.kapi.runtime.testing.mock.RecordedRequest
import com.davils.kapi.runtime.testing.mock.RecordedResponse
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.ktor.http.Headers
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.json.Json

private const val OK: Int = 200

private const val DOCUMENT: String =
    """
        |openapi: 3.1.0
        |info:
        |  title: Entries
        |  version: 1.0.0
        |paths:
        |  /entry:
        |    get:
        |      responses:
        |        "200":
        |          description: The entry
        |          content:
        |            application/json:
        |              schema:
        |                type: object
        |                required: [id, deletedAt]
        |                properties:
        |                  id: { type: string }
        |                  deletedAt: { type: [string, "null"] }
        |                  note: { type: string }
    """

private suspend fun codesOf(codecs: Codecs): List<String> {
    val codec = codecs.codecFor(MediaType.Json).shouldNotBeNull()
    val request = RecordedRequest(
        method = "GET",
        url = Url("https://api.example.com/entry"),
        headers = Headers.Empty,
        body = ByteString(),
    )
    val response = RecordedResponse(
        status = OK,
        headers = headersOf(name = "Content-Type", value = "application/json"),
        body = codec.encode(Entry.serializer(), Entry(id = "1", deletedAt = null)),
    )
    val report = contractCheck(documentOf(DOCUMENT.trimMargin())).check(listOf(RecordedExchange(request, response)))
    return report.codes.map { code -> code.value.substringAfterLast('.') }
}

class RequiredNullContractTest : FunSpec({
    test("an answer with a required property that is null keeps the contract") {
        codesOf(Codecs.Default) shouldBe emptyList()
    }

    test("a JSON of the application that leaves out nulls breaks it") {
        codesOf(codecs { json = Json { explicitNulls = false } }) shouldBe listOf("body-invalid")
    }
})
