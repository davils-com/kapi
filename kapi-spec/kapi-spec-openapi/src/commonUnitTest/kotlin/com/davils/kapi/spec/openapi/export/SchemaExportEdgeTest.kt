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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.openapi.export

import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.openapi.fixture.document31
import com.davils.kapi.spec.openapi.fixture.document32
import com.davils.kapi.spec.openapi.fixture.readable31
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

private const val PET: String = "Pet"

private const val SHAPE: String = "Shape"

private const val SHELTER: String = "Shelter"

private val animalsFile: DocumentUri = DocumentUri("memory:/api/animals.yaml")

private const val OPEN: String = $$"""
    Shape:
      oneOf: [{$ref: '#/components/schemas/Circle'}, {$ref: '#/components/schemas/Square'}]
      discriminator: {propertyName: kind, defaultMapping: Square}
    Circle: {type: object, properties: {kind: {type: string}}}
    Square: {type: object, properties: {kind: {type: string}}}
    Pet: {type: object, discriminator: {propertyName: kind, defaultMapping: Cat}}
    Cat: {allOf: [{$ref: '#/components/schemas/Pet'}]}
    Shelter: {type: array, items: {$ref: '#/components/schemas/Pet'}}
"""

private const val MIXED: String = $$"""
    Shape:
      oneOf:
        - {$ref: '#/components/schemas/Circle', description: A circle}
        - {$ref: '#/components/schemas/Circle', required: [radius]}
        - {type: object, required: [kind]}
        - true
      discriminator: {propertyName: kind}
    Circle: {type: object, required: [kind], properties: {kind: {type: string}}}
"""

private const val MIXED_EXPORTED: String = $$"""{"oneOf": [
  {
    "$ref": "#/$defs/Circle", "description": "A circle",
    "properties": {"kind": {"const": "Circle"}}, "required": ["kind"]
  },
  {"$ref": "#/$defs/Circle", "properties": {"kind": {"const": "Circle"}}, "required": ["radius"]},
  {"type": "object", "required": ["kind"]},
  true
]}"""

private const val ABSTRACT: String = $$"""
    Pet:
      type: object
      required: [kind]
      properties: {kind: {$ref: '#/components/schemas/Kind'}}
      discriminator: {propertyName: kind}
    Kind: {enum: [Cat, 7, null]}
    Cat: {allOf: [{$ref: '#/components/schemas/Pet'}]}
    Shelter: {type: array, items: {$ref: '#/components/schemas/Pet'}}
    Plant:
      type: object
      properties: {kind: {enum: [Plant, Tree]}}
      discriminator: {propertyName: kind}
    Tree: {allOf: [{$ref: '#/components/schemas/Plant'}]}
    Garden: {type: array, items: {$ref: '#/components/schemas/Plant'}}
"""

private const val DANGLING: String = $$"""
    Pet: {$ref: '#/components/schemas/Missing'}
    Bag: {$ref: '#/components/parameters/Limit'}
    Shape:
      oneOf: [{$ref: '#/components/schemas/Circle'}]
      discriminator: {propertyName: kind, mapping: {round: 'http://[', square: '#/components/parameters/Limit'}}
    Circle: {type: object, required: [kind], properties: {kind: {type: string}}}
"""

private const val CIRCULAR: String = $$"""
    Pet: {allOf: [{$ref: '#/components/schemas/Named'}], required: [id, name]}
    Named: {allOf: [{$ref: '#/components/schemas/Pet'}], properties: {id: {readOnly: true}, name: true}}
"""

private const val MAIN: String = $$"""
paths: {}
components:
  schemas:
    Owner: {type: object, properties: {home: {type: object}, second: {$ref: '#/components/schemas/Owner/properties/home'}}}
    Shelter: {type: object, properties: {star: {$ref: 'animals.yaml#/Animal'}}}
"""

private const val ANIMALS: String = $$"""
Animal:
  oneOf: [{$ref: '#/Cat'}]
  discriminator: {propertyName: kind, mapping: {cat: '#/Cat'}}
Cat: {type: object, required: [kind], properties: {kind: {type: string}}}
"""

private const val CAT_TAG: String = """"properties":{"kind":{"const":"Cat"}}"""

class SchemaExportEdgeTest : FunSpec({
    context("a discriminator with a default") {
        test("allows an alternative whatever the property says") {
            val exports = Exports(document32(Exports.textOf(OPEN)), SchemaUse.Input)

            exports.written(SHAPE) shouldBe
                json($$"""{"anyOf": [{"$ref": "#/$defs/Circle"}, {"$ref": "#/$defs/Square"}]}""")
        }

        test("allows every member of a family whatever the property says") {
            val exports = Exports(document32(Exports.textOf(OPEN)), SchemaUse.Input)
            exports.of(SHELTER).refusals.shouldBeEmpty()

            exports.definition("Pet+any") shouldBe
                json($$"""{"anyOf": [{"$ref": "#/$defs/Pet"}, {"$ref": "#/$defs/Cat"}]}""")
        }
    }

    context("a discriminator") {
        test("marks only alternatives that have a name, and never overwrites what one says itself") {
            Exports.of(MIXED).written(SHAPE) shouldBe json(
                MIXED_EXPORTED,
            )
        }

        test("leaves out a base that none of its values stands for") {
            val exports = Exports.of(ABSTRACT)
            exports.of(SHELTER).refusals.shouldBeEmpty()
            exports.of("Garden").refusals.shouldBeEmpty()

            exports.definition("Pet+any").toString() shouldBe
                $$"""{"oneOf":[{"$ref":"#/$defs/Cat",$$CAT_TAG,"required":["kind"]}]}"""
            exports.definition("Plant+any").toString() shouldContain $$"""{"$ref":"#/$defs/Plant","""
        }
    }

    context("a reference") {
        test("that leads to no schema is refused") {
            val exports = Exports(readable31(Exports.textOf(DANGLING)), SchemaUse.Input)
            val messages = listOf(PET, "Bag").flatMap { name -> exports.of(name).refusals }
            val mapped = exports.of(SHAPE).refusals.map(ExportRefusal::message)

            messages.map(ExportRefusal::message) shouldContainExactly listOf(
                """The reference "#/components/schemas/Missing" leads to no schema""",
                """The reference "#/components/parameters/Limit" leads to no schema""",
            )
            mapped shouldContainExactly listOf(
                """The discriminator maps "round" to no schema""",
                """The discriminator maps "square" to no schema""",
            )
        }

        test("in a circle of parts ends") {
            val written = Exports.of(CIRCULAR).written(PET)

            written.toString() shouldContain """"required":["name"]"""
        }

        test("out of the components and into another file leads to a definition with a name of its own") {
            val documents = mapOf(animalsFile to ANIMALS)
            val exports = Exports(document31(MAIN, documents), SchemaUse.Input)

            exports.of("Owner").definitions shouldContainExactly listOf("home")
            exports.of(SHELTER).definitions shouldContainExactly listOf("Animal", "Cat")
            exports.definition("Animal").toString() shouldContain """{"kind":{"enum":["cat","Cat"]}}"""
        }
    }

    context("a refusal") {
        test("equals one with the same message and place") {
            val exports = Exports(readable31(Exports.textOf(DANGLING)), SchemaUse.Input)
            val [first, second] = listOf(PET, "Bag").map { name -> exports.of(name).refusals.single() }
            val again = exports.of(PET).refusals.single()

            first shouldBe again
            first.hashCode() shouldBe again.hashCode()
            first shouldNotBe second
            first shouldNotBe ExportRefusal(first.message, null)
            first shouldNotBe first.message
        }

        test("and a schema say what they are") {
            val exports = Exports.of(CIRCULAR)

            exports.of(PET).toString() shouldBe "ExportedSchema(2 definitions)"
        }
    }
})
