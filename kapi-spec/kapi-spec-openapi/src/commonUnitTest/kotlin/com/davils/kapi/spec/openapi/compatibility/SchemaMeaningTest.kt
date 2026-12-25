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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.fixture.head31
import com.davils.kapi.spec.openapi.fixture.readable
import com.davils.kapi.spec.openapi.fixture.reading
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private const val ONE_OF: String = "one-of"

private const val TYPE_CHANGED: String = "type-changed"

private const val INCOMPLETE: String = "incomplete"

private const val ACCEPTS: String = "accepts"

private const val CARD: String = "Card: {type: object, required: [number], properties: {number: {type: string}}}"

private const val CASH: String = "Cash: {type: object, required: [amount], properties: {amount: {type: integer}}}"

private const val FREE: String = "Order: {type: object}"

private const val CHOICE: String =
    $$"Order: {oneOf: [{$ref: '#/components/schemas/Card'}, {$ref: '#/components/schemas/Cash'}]}"

private fun request(order: String): String = $$"""
    |paths:
    |  /orders:
    |    post:
    |      requestBody:
    |        content:
    |          application/json: {schema: {$ref: '#/components/schemas/Order'}}
    |      responses: {'204': {description: OK}}
    |components:
    |  schemas:
    |    $$CARD
    |    $$CASH
    |    $$order
""".trimMargin()

private fun response(order: String): String = $$"""
    |paths:
    |  /orders:
    |    get:
    |      responses:
    |        '200':
    |          description: OK
    |          content:
    |            application/json: {schema: {$ref: '#/components/schemas/Order'}}
    |components:
    |  schemas:
    |    $$CARD
    |    $$CASH
    |    $$order
""".trimMargin()

private fun media(content: String): String = """
    |paths:
    |  /orders:
    |    post:
    |      requestBody:
    |        content: {application/json: $content}
    |      responses:
    |        '200':
    |          description: OK
""".trimMargin()

private fun answer(content: String): String = """
    |paths:
    |  /orders:
    |    get:
    |      responses:
    |        '200':
    |          description: OK
    |          content: {application/json: $content}
""".trimMargin()

private fun pets(lives: String = "integer", cat: String = "cat", dog: String = "string"): String = $$"""
    |paths:
    |  /pets:
    |    get:
    |      responses:
    |        '200':
    |          description: OK
    |          content:
    |            application/json: {schema: {$ref: '#/components/schemas/Pet'}}
    |components:
    |  schemas:
    |    Pet:
    |      type: object
    |      required: [kind]
    |      properties: {kind: {type: string}}
    |      discriminator: {propertyName: kind, mapping: {$$cat: '#/components/schemas/Cat'}}
    |    Cat:
    |      allOf:
    |        - {$ref: '#/components/schemas/Pet'}
    |        - {type: object, properties: {lives: {type: $$lives}}}
    |    Dog:
    |      allOf:
    |        - {$ref: '#/components/schemas/Pet'}
    |    Puppy:
    |      allOf:
    |        - {$ref: '#/components/schemas/Dog'}
    |        - {type: object, properties: {toy: {type: $$dog}}}
""".trimMargin()

private fun told(mapping: String, beside: String = ""): String = $$"""
    |paths:
    |  /pets:
    |    get:
    |      parameters: [{$ref: '#/components/parameters/Cow'}]
    |      responses:
    |        '200':
    |          description: OK
    |          content:
    |            application/json: {schema: {discriminator: {propertyName: kind, mapping: $$mapping}}}
    |components:
    |  parameters:
    |    Cow: {name: cow, in: query, schema: {type: string}}
    |$$beside
""".trimMargin()

private suspend fun document30(order: String): Document {
    val head = listOf("openapi: 3.0.3") + head31.drop(1)
    return reading(head + request(order).lines()).readable()
}

class SchemaMeaningTest : FunSpec({
    context("a free object and a choice of two components") {
        test("break clients of a request once the choice comes") {
            (request(FREE) to request(CHOICE)).outcome() shouldBe listOf(ONE_OF to clientsBreak)
            (request(CHOICE) to request(FREE)).outcome() shouldBe listOf(ONE_OF to providersBreak)
        }

        test("break clients of a response once the choice goes") {
            (response(CHOICE) to response(FREE)).outcome() shouldBe listOf(ONE_OF to clientsBreak)
            (response(FREE) to response(CHOICE)).outcome() shouldBe listOf(ONE_OF to providersBreak)
        }
    }

    context("an object") {
        test("reports a name beside an allOf that is no longer required") {
            val joined = $$"Order: {allOf: [{$ref: '#/components/schemas/Card'}], required: [id]}"
            val loose = $$"Order: {allOf: [{$ref: '#/components/schemas/Card'}]}"

            (response(joined) to response(loose)).outcome().first() shouldBe ("property-optional" to clientsBreak)
            (request(loose) to request(joined)).outcome().first() shouldBe ("property-required" to clientsBreak)
        }

        test("reports a type its further values get or lose") {
            val typed = "Order: {type: object, additionalProperties: {type: string}}"

            (request(FREE) to request(typed)).outcome() shouldBe listOf(ACCEPTS to clientsBreak)
            (request(typed) to request(FREE)).outcome() shouldBe listOf(ACCEPTS to providersBreak)
            (response(typed) to response(FREE)).outcome() shouldBe listOf(ACCEPTS to clientsBreak)
            (response(FREE) to response(typed)).outcome() shouldBe listOf(ACCEPTS to providersBreak)
        }
    }

    context("a base schema with a discriminator") {
        test("compares the schemas that extend it, also through another one") {
            (pets() to pets()).rules().shouldBeEmpty()
            (pets() to pets(lives = "string")).outcome() shouldBe listOf(TYPE_CHANGED to bothBreak)
            (pets() to pets(dog = "boolean")).outcome() shouldBe listOf(TYPE_CHANGED to bothBreak)
        }

        test("reports a value of the mapping that changes") {
            val expected = listOf("discriminator" to providersBreak, "discriminator" to clientsBreak)

            (pets() to pets(cat = "kitty")).outcome() shouldBe expected
        }

        test("reports a value of the mapping whose schema cannot be compared once its target changes") {
            val unread = told("{cat: 'cats.yaml#/Cat', dog: 'a b', cow: '#/components/parameters/Cow'}")
            val moved = told("{cat: 'cat.yaml#/Cat', dog: 'a b', cow: '#/components/parameters/Cow'}")

            (unread to unread).rules().shouldBeEmpty()
            (unread to moved).outcome() shouldBe listOf(INCOMPLETE to bothBreak)
        }

        test("compares the schema of a value that stands outside of the components") {
            val held = $$"  schemas: {Held: {$ref: '#/x-cat'}}"
            val before = told(mapping = "{cat: '#/x-cat'}", beside = "$held\nx-cat: {type: string}")
            val after = told(mapping = "{cat: '#/x-cat'}", beside = "$held\nx-cat: {type: integer}")

            (before to before).rules().shouldBeEmpty()
            (before to after).outcome() shouldBe listOf(TYPE_CHANGED to bothBreak)
        }
    }

    context("a media type") {
        test("without a schema accepts everything") {
            val order = "{schema: {type: object, required: [id]}}"

            (answer(order) to answer("{}")).outcome() shouldBe listOf(ACCEPTS to clientsBreak)
            (media("{}") to media(order)).outcome() shouldBe listOf(ACCEPTS to clientsBreak)
            (media(order) to media("{}")).outcome() shouldBe listOf(ACCEPTS to providersBreak)
            (media("{}") to media("{schema: {}}")).rules().shouldBeEmpty()
        }

        test("compares the schema of its items") {
            val before = answer("{itemSchema: {type: object, properties: {id: {type: integer}}}}")
            val after = answer("{itemSchema: {type: object, properties: {id: {type: string}}}}")

            (before to after).rules32() shouldBe listOf(TYPE_CHANGED)
        }

        test("reports an encoding it does not judge") {
            val before = media("{schema: {type: object}, encoding: {file: {contentType: image/png}}}")
            val after = media("{schema: {type: object}, encoding: {file: {contentType: image/gif}}}")

            (before to after).outcome() shouldBe listOf(INCOMPLETE to bothBreak)
        }

        test("reports a media type that leads nowhere") {
            val missing = answer($$"{$ref: '#/components/mediaTypes/Missing'}")
            val plain = answer("{schema: {type: string}}")

            (missing to plain).rules32() shouldBe listOf(INCOMPLETE)
            (plain to missing).rules32() shouldBe listOf(INCOMPLETE)
        }

        test("reports an encoding by position it does not judge") {
            val plain = answer("{itemSchema: {type: string}}")
            val prefixed = answer("{itemSchema: {type: string}, prefixEncoding: [{contentType: text/plain}]}")
            val repeated = answer("{itemSchema: {type: string}, itemEncoding: {contentType: text/plain}}")

            (plain to prefixed).rules32() shouldBe listOf(INCOMPLETE)
            (repeated to plain).rules32() shouldBe listOf(INCOMPLETE)
            (repeated to repeated).rules32().shouldBeEmpty()
        }
    }

    context("schemas that mean the same") {
        test("are not reported") {
            val reference = $$"Order: {$ref: '#/components/schemas/Card'}"
            val wrapped = $$"Order: {description: Paid, allOf: [{$ref: '#/components/schemas/Card'}]}"
            val nullable = "Order: {type: [string, 'null'], multipleOf: 1}"
            val listed = "Order: {anyOf: [{type: string}, {type: 'null'}]}"
            val whole = "Order: {type: integer, multipleOf: 1}"
            val pointed = "Order: {type: integer, multipleOf: 1.0}"

            (request(reference) to request(wrapped)).rules().shouldBeEmpty()
            (response(wrapped) to response(reference)).rules().shouldBeEmpty()
            (request(nullable) to request(listed)).rules().shouldBeEmpty()
            (response(listed) to response(nullable)).rules().shouldBeEmpty()
            (request(whole) to request(pointed)).rules().shouldBeEmpty()
        }

        test("are not reported when a nullable has no type") {
            val before = document30("Order: {description: Any}")
            val after = document30("Order: {description: Any, nullable: true}")

            OpenApi.compare(baseline = before, candidate = after).changes.shouldBeEmpty()
        }

        test("remain a note for clients when a string becomes a string or a number") {
            val choice = "Order: {anyOf: [{type: string}, {type: integer}]}"

            (request("Order: {type: string}") to request(choice)).outcome() shouldBe listOf("any-of" to providersBreak)
        }
    }

    context("keywords the comparison does not judge") {
        test("are reported once they change") {
            val keywords = listOf(
                "not: {type: string}",
                "if: {type: string}",
                "contains: {type: string}",
                "prefixItems: [{type: string}]",
                "patternProperties: {x: {type: string}}",
                "propertyNames: {maxLength: 5}",
                "unevaluatedProperties: false",
                "unevaluatedItems: false",
                "dependentSchemas: {x: {type: string}}",
                "contentSchema: {type: string}",
                "minContains: 2",
                "xml: {name: order}",
                $$"$dynamicRef: '#node'",
            )

            keywords.forEach { keyword ->
                (request("Order: {}") to request("Order: {$keyword}")).outcome() shouldBe
                    listOf(INCOMPLETE to bothBreak)
            }
        }

        test("report a property that needs another one") {
            val needing = "Order: {dependentRequired: {card: [owner]}}"

            (request("Order: {}") to request(needing)).outcome() shouldBe listOf("dependent-required" to clientsBreak)
        }
    }
})
