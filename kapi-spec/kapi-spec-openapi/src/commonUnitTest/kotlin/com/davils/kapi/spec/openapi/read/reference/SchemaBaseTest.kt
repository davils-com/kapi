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

package com.davils.kapi.spec.openapi.read.reference

import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.openapi.fixture.EMPTY_PATHS
import com.davils.kapi.spec.openapi.fixture.codes
import com.davils.kapi.spec.openapi.fixture.defined
import com.davils.kapi.spec.openapi.fixture.document
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.readingWith
import com.davils.kapi.spec.openapi.fixture.schema
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

private const val ID: String = $$"$id: https://example.com/schemas/pet"

private const val ELSEWHERE: String = "item.yaml"

private const val ITEM: String = "Item: {type: string}"

private val files: Map<DocumentUri, String> = mapOf(DocumentUri("memory:/api/item.yaml") to "{type: string}\n")

private suspend fun petOf(vararg schemas: String): Reading {
    val lines = schemas.map { schema -> "    $schema" }
    return readingWith(files, head31 + listOf(EMPTY_PATHS, "components:", "  schemas:") + lines)
}

private fun Reading.targetOf(property: String): String {
    val properties = document().schema("Pet").properties
    val definition = properties[property].defined()
    val reference = definition.reference.shouldNotBeNull()
    return reference.target.toString()
}

private fun pet(reference: String, identity: String = ID): String =
    $$"Pet: {$$identity, $defs: {$$ITEM}, properties: {item: {$ref: '$$reference'}}}"

class SchemaBaseTest : FunSpec({
    context("a reference inside a schema with an id") {
        test("leads into the schema when it is only a fragment that the schema holds") {
            val reading = petOf(pet($$"#/$defs/Item"))

            reading.diagnostics.shouldBeEmpty()
            reading.targetOf("item") shouldBe $$"memory:/api/petstore.yaml#/components/schemas/Pet/$defs/Item"
        }

        test("leads to the schema itself when it is an empty fragment") {
            petOf(pet("#")).targetOf("item") shouldBe "memory:/api/petstore.yaml#/components/schemas/Pet"
        }

        test("is read the same way where only a part of the schema is the target of another reference") {
            val owner = $$"Owner: {$ref: '#/components/schemas/Pet/properties/item'}"
            val reading = petOf(owner, pet($$"#/$defs/Item"))

            reading.diagnostics.shouldBeEmpty()
        }

        test("is reported when the id as base gives another target") {
            listOf(ELSEWHERE, "#/components/schemas/Other").forEach { reference ->
                val reading = petOf("Other: {type: string}", pet(reference))

                reading.codes() shouldBe listOf(DiagnosticCodes.REFERENCE_BASE)
                reading.document()
            }
        }

        test("is not reported when the id as base gives the same target") {
            petOf(pet(ELSEWHERE, identity = $$"$id: pet.yaml")).diagnostics.shouldBeEmpty()
        }

        test("is reported when it names a query or a host, which the id as base completes differently") {
            listOf("?v=1#/Item", "//example.com/item.yaml").forEach { reference ->
                petOf(pet(reference)).codes() shouldContain DiagnosticCodes.REFERENCE_BASE
            }
        }

        test("is not reported when it is absolute, which no base changes") {
            petOf(pet("https://example.com/item.yaml")).codes() shouldBe listOf(DiagnosticCodes.LOAD_REMOTE)
            petOf(pet("memory:/api/item.yaml")).diagnostics.shouldBeEmpty()
        }

        test("is reported when the id is no URI, so that nothing resolves against it") {
            petOf(pet(ELSEWHERE, identity = $$"$id: 'no uri'")).codes() shouldContain DiagnosticCodes.REFERENCE_BASE
        }

        test("is an error when its fragment is no pointer") {
            petOf(pet("#Item")).codes() shouldBe listOf(DiagnosticCodes.REFERENCE_POINTER)
        }

        test("resolves an id inside of another one against it") {
            val inner = $$"{$id: 'item/', $defs: {Leaf: {type: string}}, properties: {leaf: {$ref: '#/$defs/Leaf'}}}"
            val outer = $$"Pet: {$id: https://example.com/schemas/, properties: {item: $$inner}}"
            val lost = $$"Pet: {$id: 'no uri', properties: {item: $$inner}}"

            petOf(outer).diagnostics.shouldBeEmpty()
            petOf(lost).codes() shouldNotContain DiagnosticCodes.REFERENCE_BASE
        }

        test("resolves against the document when the id is only a fragment") {
            petOf(pet(ELSEWHERE, identity = $$"$id: '#pet'")).diagnostics.shouldBeEmpty()
        }
    }
})
