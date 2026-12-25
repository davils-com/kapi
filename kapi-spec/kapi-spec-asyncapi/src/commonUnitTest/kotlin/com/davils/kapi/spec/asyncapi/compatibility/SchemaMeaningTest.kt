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

package com.davils.kapi.spec.asyncapi.compatibility

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val RECEIVE: String = "receive"

private const val SEND: String = "send"

private const val ONE_OF: String = "one-of"

private const val ACCEPTS: String = "accepts"

private const val INCOMPLETE: String = "incomplete"

private fun document(action: String, payload: String, schemas: String = ""): String = $$"""
    |channels:
    |  orders:
    |    address: orders
    |    messages:
    |      order: {payload: $$payload}
    |operations:
    |  ordering:
    |    action: $$action
    |    channel: {$ref: '#/channels/orders'}
    |components:
    |  schemas: {$$schemas}
""".trimMargin()

private suspend fun received(before: String, after: String): List<Pair<String, Any>> =
    (document(action = RECEIVE, payload = before) to document(action = RECEIVE, payload = after)).outcome()

private suspend fun sent(before: String, after: String): List<Pair<String, Any>> =
    (document(action = SEND, payload = before) to document(action = SEND, payload = after)).outcome()

private fun pets(lives: String): String = $$"""
    |Pet: {type: object, required: [kind], discriminator: kind, properties: {kind: {type: string}}},
    |Cat: {allOf: [{$ref: '#/components/schemas/Pet'}, {type: object, properties: {lives: {type: $$lives}}}]}
""".trimMargin().replace(oldValue = "\n", newValue = " ")

class SchemaMeaningTest : FunSpec({
    context("the payload of a message") {
        val free = "{type: object}"
        val choice = "{oneOf: [{type: object, required: [a]}, {type: object, required: [b]}]}"

        test("is judged as a whole when a choice comes or goes") {
            received(before = free, after = choice) shouldBe listOf(ONE_OF to clientsBreak)
            received(before = choice, after = free) shouldBe listOf(ONE_OF to providersBreak)
            sent(before = choice, after = free) shouldBe listOf(ONE_OF to clientsBreak)
        }

        test("reports names that are no longer required and the type of further values") {
            val typed = "{type: object, additionalProperties: {type: string}}"

            sent(before = "{type: object, required: [a]}", after = free) shouldBe
                listOf("property-optional" to clientsBreak)
            received(before = free, after = typed) shouldBe listOf(ACCEPTS to clientsBreak)
            sent(before = typed, after = free) shouldBe listOf(ACCEPTS to clientsBreak)
        }

        test("compares the schemas that extend a base with a discriminator") {
            val pet = $$"{$ref: '#/components/schemas/Pet'}"
            val before = document(action = SEND, payload = pet, schemas = pets("integer"))
            val after = document(action = SEND, payload = pet, schemas = pets("string"))

            (before to before).rules().shouldBeEmpty()
            (before to after).outcome() shouldBe listOf("type-changed" to bothBreak)
        }

        test("compares the schemas the mapping of a discriminator names, and passes what names none") {
            val mapping = "{cat: '#/components/schemas/Cat', dog: 5, cow: 'a b', pig: '#/components/schemas/Missing'}"
            val payload = "{schemaFormat: application/vnd.oai.openapi;version=3.0.0, schema: " +
                "{type: object, discriminator: {propertyName: kind, mapping: $mapping}}}"
            val schemas = $$"Held: {$ref: '#/components/schemas/Cat'}, Lost: {$ref: 'cats.yaml'}, Cat: "
            val before = document(SEND, payload, "$schemas{type: string}")
            val after = document(SEND, payload, "$schemas{type: integer}")

            (before to before).rules().shouldBeEmpty()
            (before to after).outcome() shouldBe listOf("type-changed" to bothBreak)
        }

        test("reads an exclusive bound alone or beside a looser one") {
            val beside = "{exclusiveMinimum: 6, minimum: 5, exclusiveMaximum: 9, maximum: 10}"
            val alone = "{exclusiveMinimum: 6, exclusiveMaximum: 9}"

            received(before = beside, after = alone).shouldBeEmpty()
            received(before = alone, after = alone.replace(oldValue = "6", newValue = "7")) shouldBe
                listOf("minimum" to clientsBreak)
        }

        test("compares a value that is no schema as it is written") {
            listOf("5", "text", "null", "[1]").forEach { value ->
                val written = "{additionalProperties: $value}"

                received(written, written).shouldBeEmpty()
                received(before = written, after = "{additionalProperties: other}") shouldBe
                    listOf("opaque" to bothBreak)
            }
        }

        test("compares the tighter of two bounds") {
            val low = "{type: integer, exclusiveMinimum: 3, minimum: 5, exclusiveMaximum: 20, maximum: 10}"
            val same = "{type: integer, exclusiveMinimum: 4, minimum: 5, exclusiveMaximum: 15, maximum: 10}"
            val higher = "{type: integer, exclusiveMinimum: 3, minimum: 6, exclusiveMaximum: 20, maximum: 9}"

            received(before = low, after = same).shouldBeEmpty()
            received(before = low, after = higher) shouldBe listOf("maximum" to clientsBreak, "minimum" to clientsBreak)
        }

        test("reports keywords the comparison does not judge") {
            val keywords = listOf(
                "not: {type: string}",
                "if: {type: string}",
                "then: {type: string}",
                "contains: {type: string}",
                "propertyNames: {maxLength: 5}",
                "patternProperties: {x: {type: string}}",
                "dependencies: {x: {type: string}}",
                "items: [{type: string}]",
                "prefixItems: [{type: string}]",
                "minContains: 1",
                "xml: {name: pet}",
            )

            keywords.forEach { keyword ->
                received(before = "{}", after = "{$keyword}") shouldBe listOf(INCOMPLETE to bothBreak)
            }
            received(before = "{}", after = "{dependencies: {a: [b]}}") shouldBe
                listOf("dependent-required" to clientsBreak)
            received(before = "{}", after = "{additionalItems: false}").shouldBeEmpty()
        }

        test("breaks both sides when a schema of the items becomes a tuple") {
            val tuple = "{items: [{type: integer}], additionalItems: false}"
            val outcome = received(before = "{items: {type: string}}", after = tuple)

            outcome shouldBe listOf("items" to providersBreak, INCOMPLETE to bothBreak, INCOMPLETE to bothBreak)
        }
    }
})
