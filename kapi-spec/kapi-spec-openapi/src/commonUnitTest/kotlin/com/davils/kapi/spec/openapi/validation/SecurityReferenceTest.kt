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

package com.davils.kapi.spec.openapi.validation

import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.openapi.fixture.EMPTY_PATHS
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.document
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.head32
import com.davils.kapi.spec.openapi.fixture.partial
import com.davils.kapi.spec.openapi.fixture.readingWith
import com.davils.kapi.spec.openapi.fixture.rewritten
import com.davils.kapi.spec.openapi.model.security.HttpScheme
import com.davils.kapi.spec.openapi.model.security.SecurityRequirement
import com.davils.kapi.spec.openapi.resolve
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val LOCAL: String = "#/components/securitySchemes/key"

private const val SHARED: String = "shared.yaml#/components/securitySchemes/token"

private const val SCHEMES: String =
    "components: {securitySchemes: {key: {type: apiKey, name: X-Key, in: header}, my.tls: {type: mutualTLS}}}"

private val shared: Map<DocumentUri, String> = mapOf(
    DocumentUri("memory:/api/shared.yaml") to
        "{components: {securitySchemes: {token: {type: http, scheme: bearer}}}, info: {title: Shared}}\n",
)

private suspend fun requiring(key: String, head: List<String> = head32): Reading =
    readingWith(shared, head + listOf("security: [{'$key': []}]", EMPTY_PATHS, SCHEMES))

private fun requirementOf(document: Document): SecurityRequirement = document.security.single()

private fun keysOf(document: Document): Set<String> = requirementOf(document).schemes.keys

private fun referencesOf(document: Document): Map<String, Reference> = requirementOf(document).references

class SecurityReferenceTest : FunSpec({
    context("a security requirement of OpenAPI 3.2") {
        test("may name a scheme by its URI, in the document or in another") {
            listOf(LOCAL, SHARED).forEach { key ->
                val reading = requiring(key)

                reading.diagnostics.shouldBeEmpty()
                referencesOf(reading.document()).keys shouldBe setOf(key)
            }
        }

        test("is an error when the URI leads to no place the reader can follow") {
            requiring("#key").codes() shouldContain DiagnosticCodes.REFERENCE_POINTER
        }

        test("resolves the URI to the scheme and keeps it when it is written") {
            val document = requiring(SHARED).document()
            val reference = referencesOf(document).getValue(SHARED)

            (document.resolve(reference) as? HttpScheme)?.scheme shouldBe "bearer"
            keysOf(document.rewritten()) shouldBe setOf(SHARED)
        }

        test("means the component where a key is the name of one") {
            val reading = requiring("my.tls")

            reading.diagnostics.shouldBeEmpty()
            referencesOf(reading.document()).shouldBeEmpty()
        }

        test("is an error when the URI leads to no security scheme, and keeps the key") {
            val keys = listOf("#/components/securitySchemes/none", "#/info", "other.yaml#/a", "shared.yaml#/info")
            keys.forEach { key ->
                val reading = requiring(key)

                reading.codes() shouldContain DiagnosticCodes.SECURITY_UNKNOWN_SCHEME
                keysOf(reading.partial()) shouldBe setOf(key)
            }
        }
    }

    context("a security requirement of OpenAPI 3.1") {
        test("names components only") {
            requiring(LOCAL, head31).codes() shouldBe listOf(DiagnosticCodes.SECURITY_UNKNOWN_SCHEME)
        }
    }
})
