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

import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.fixture.document
import com.davils.kapi.spec.openapi.fixture.readable31
import com.davils.kapi.spec.openapi.fixture.reading30
import com.davils.kapi.spec.testing.Corpus
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.JsonPrimitive

private const val PET: String = "Pet"

private const val OWNER: String = "Owner"

private const val ACCOUNT: String = "Account"

private const val STONE: String = "Stone"

private const val EXTENDED: String = "Extended"

private val unreadable: Set<String> = setOf("hostile", "response-links")

private const val CIRCLE: String = $$"""
    Pet: {type: object, required: [name], properties: {name: {type: string}, owner: {$ref: '#/components/schemas/Owner'}}}
    Owner: {type: object, properties: {pets: {type: array, items: {$ref: '#/components/schemas/Pet'}}}}
    Stone: {type: string}
"""

private const val SPLIT: String = $$"""
    Account:
      type: object
      required: [id, secret, name]
      minProperties: 1
      dependentRequired: {id: [name], name: [id, secret]}
      properties:
        id: {type: integer, readOnly: true}
        secret: {$ref: '#/components/schemas/Secret'}
        name: {type: string}
    Secret: {type: string, writeOnly: true}
    Extended:
      allOf: [{$ref: '#/components/schemas/Account'}, {type: object, properties: {note: {type: string}}}]
      required: [id, secret, note]
"""

private const val FAMILY: String = $$"""
    Pet:
      type: object
      required: [kind]
      properties: {kind: {type: string}}
      discriminator: {propertyName: kind, mapping: {cat: Cat, tiger: '#/components/schemas/Cat'}}
    Cat: {allOf: [{$ref: '#/components/schemas/Pet'}, {type: object, properties: {lives: {type: integer}}}]}
    Dog: {allOf: [{$ref: '#/components/schemas/Pet'}, {type: object, properties: {barks: {type: boolean}}}]}
    Shelter: {type: object, properties: {star: {$ref: '#/components/schemas/Pet'}}}
"""

private const val UNION: String = $$"""
    Shape:
      oneOf: [{$ref: '#/components/schemas/Circle'}, {$ref: '#/components/schemas/Square'}]
      discriminator: {propertyName: kind, mapping: {round: '#/components/schemas/Circle'}}
    Circle: {type: object, required: [kind], properties: {kind: {type: string}}}
    Square: {type: object, required: [kind], properties: {kind: {type: string}}}
"""

private const val BROKEN_UNION: String = $$"""
    Shape:
      oneOf: [{$ref: '#/components/schemas/Circle'}]
      discriminator: {propertyName: kind, mapping: {round: '#/components/schemas/Missing'}}
    Circle: {type: object, required: [kind], properties: {kind: {type: string}}}
    Stone: {type: string}
    Bag: {type: array, items: {$ref: '#/components/schemas/Shape'}}
"""

private const val NOISY: String = $$"""
    Pet:
      $id: https://example.com/pet
      $anchor: pet
      $comment: internal
      title: A pet
      description: An animal
      type: object
      deprecated: true
      xml: {name: pet}
      externalDocs: {url: 'https://example.com'}
      x-internal: secret
      unknownKeyword: secret
      minProperties: 1
      maxProperties: 9
      properties:
        code: {type: string, minLength: 1, maxLength: 9, pattern: '^[a-z]+$', default: a, examples: [b]}
        size: {type: number, exclusiveMinimum: 0, maximum: 10.5, multipleOf: 0.5}
        tags: {type: array, items: {type: string}, minItems: 1, maxItems: 3, uniqueItems: true}
        pair: {type: array, prefixItems: [{type: string}, true], unevaluatedItems: false, contains: {type: string}}
        file: {type: string, contentEncoding: base64, contentMediaType: application/json, contentSchema: {type: object}}
      patternProperties: {'^x-': {type: string}}
      propertyNames: {maxLength: 20}
      additionalProperties: false
      dependentSchemas: {code: {required: [size]}}
      not: {required: [forbidden]}
      if: {required: [code]}
      then: {required: [size]}
      else: {required: [tags]}
"""

private const val NOISY_EXPORTED: String = """{
  "title": "A pet", "description": "An animal", "type": "object", "deprecated": true,
  "minProperties": 1, "maxProperties": 9,
  "properties": {
    "code": {"type": "string", "minLength": 1, "maxLength": 9, "pattern": "^[a-z]+$", "default": "a", "examples": ["b"]},
    "size": {"type": "number", "exclusiveMinimum": 0, "maximum": 10.5, "multipleOf": 0.5},
    "tags": {"type": "array", "items": {"type": "string"}, "minItems": 1, "maxItems": 3, "uniqueItems": true},
    "pair": {
      "type": "array", "prefixItems": [{"type": "string"}, true],
      "unevaluatedItems": false, "contains": {"type": "string"}
    },
    "file": {
      "type": "string", "contentEncoding": "base64", "contentMediaType": "application/json",
      "contentSchema": {"type": "object"}
    }
  },
  "patternProperties": {"^x-": {"type": "string"}},
  "propertyNames": {"maxLength": 20},
  "additionalProperties": false,
  "dependentSchemas": {"code": {"required": ["size"]}},
  "not": {"required": ["forbidden"]},
  "if": {"required": ["code"]},
  "then": {"required": ["size"]},
  "else": {"required": ["tags"]}
}"""

private const val PATCHED: String = $$"""
    Pet:
      type: object
      required: [name]
      minProperties: 1
      dependentRequired: {name: [tag]}
      dependentSchemas: {name: {required: [tag]}}
      additionalProperties: {type: string}
      properties:
        name: {type: string}
        any: true
        tag: {type: array, items: {$ref: '#/components/schemas/Tag'}}
        home: {$ref: '#/components/schemas/Home'}
    Tag: {type: object, required: [label], properties: {label: {type: string}}}
    Home: {type: object, required: [street], properties: {street: {type: string}}}
"""

private const val ACCOUNT_SENT: String = $$"""{
  "type": "object", "required": ["secret", "name"], "minProperties": 1,
  "dependentRequired": {"name": ["secret"]},
  "properties": {"secret": {"$ref": "#/$defs/Secret"}, "name": {"type": "string"}}
}"""

private const val ACCOUNT_ANSWERED: String = """{
  "type": "object", "required": ["id", "name"], "minProperties": 1,
  "dependentRequired": {"id": ["name"], "name": ["id"]},
  "properties": {"id": {"type": "integer"}, "name": {"type": "string"}}
}"""

private const val SHAPE_EXPORTED: String = $$"""{"oneOf": [
  {"$ref": "#/$defs/Circle", "properties": {"kind": {"enum": ["round", "Circle"]}}, "required": ["kind"]},
  {"$ref": "#/$defs/Square", "properties": {"kind": {"const": "Square"}}, "required": ["kind"]}
]}"""

private const val FAMILY_EXPORTED: String = $$"""{"oneOf": [
  {"$ref": "#/$defs/Pet", "properties": {"kind": {"const": "Pet"}}, "required": ["kind"]},
  {"$ref": "#/$defs/Cat", "properties": {"kind": {"enum": ["cat", "tiger", "Cat"]}}, "required": ["kind"]},
  {"$ref": "#/$defs/Dog", "properties": {"kind": {"const": "Dog"}}, "required": ["kind"]}
]}"""

private const val PET_PATCHED: String = $$"""{
  "type": "object",
  "additionalProperties": {"anyOf": [{"type": "string"}, {"type": "null"}]},
  "properties": {
                    "name": {"anyOf": [{"type": "string"}, {"type": "null"}]},
                    "any": true,
                    "tag": {"anyOf": [{"type": "array", "items": {"$ref": "#/$defs/Tag"}}, {"type": "null"}]},
                    "home": {"anyOf": [{"$ref": "#/$defs/Home+patch"}, {"type": "null"}]}
  }
}"""

class SchemaExportTest : FunSpec({
    context("a reference") {
        test("leads to a definition, also when two schemas lead to each other") {
            val exports = Exports.of(CIRCLE)
            val pet = exports.of(PET)

            pet.definitions shouldContainExactly listOf(OWNER, PET)
            pet.content.toString() shouldContain $$"""{"$ref":"#/$defs/Owner"}"""
            exports.definition(PET) shouldBe pet.content
            exports.export
                .definitions(SchemaUse.Output)
                .keys
                .shouldBeEmpty()
            exports.export
                .definitions(SchemaUse.Input)
                .keys
                .toList() shouldContainExactly listOf(OWNER, PET)
        }

        test("adds no definition nobody leads to") {
            val exports = Exports.of(CIRCLE)

            exports.of(STONE).definitions.shouldBeEmpty()
            exports.export
                .definitions(SchemaUse.Input)
                .keys
                .shouldBeEmpty()
        }
    }

    context("the keywords") {
        test("are written as JSON Schema 2020-12, without what only OpenAPI or a person knows") {
            Exports.of(NOISY).written(PET) shouldBe json(NOISY_EXPORTED)
        }

        test("of OpenAPI 3.0 are translated") {
            val lines = listOf(
                "components:",
                "  schemas:",
                "    Pet: {type: integer, nullable: true, minimum: 1, exclusiveMinimum: true, example: 7}",
            )
            val exports = Exports(reading30(lines).document(), SchemaUse.Input)

            exports.written(PET) shouldBe
                json("""{"type": ["integer", "null"], "exclusiveMinimum": 1, "examples": [7]}""")
        }

        test("a schema that is true or false stays one") {
            val exports = Exports.of("Pet: true\nStone: false")

            exports.written(PET) shouldBe JsonPrimitive(true)
            exports.written(STONE) shouldBe JsonPrimitive(false)
        }
    }

    context("what only one side may write") {
        test("a value that is sent holds no property that is readOnly and does not require it") {
            Exports.of(SPLIT).written(ACCOUNT) shouldBe json(ACCOUNT_SENT)
        }

        test("a value that is answered holds no property that is writeOnly, also through a reference") {
            Exports.of(SPLIT, SchemaUse.Output).written(ACCOUNT) shouldBe json(ACCOUNT_ANSWERED)
        }

        test("a schema that extends another does not require what the other hides") {
            val sent = Exports.of(SPLIT).written(EXTENDED)
            val answered = Exports.of(SPLIT, SchemaUse.Output).written(EXTENDED)

            sent.toString() shouldContain """"required":["secret","note"]"""
            answered.toString() shouldContain """"required":["id","note"]"""
        }

        test("the two uses of one export keep definitions of their own") {
            val exports = Exports.of(SPLIT)
            SchemaUse.entries.forEach { use -> exports.of(EXTENDED, use).refusals.shouldBeEmpty() }
            val sent = exports.export.definitions(SchemaUse.Input).getValue(ACCOUNT)
            val answered = exports.export.definitions(SchemaUse.Output).getValue(ACCOUNT)

            sent shouldNotBe answered
        }
    }

    context("a discriminator") {
        test("becomes the constant of its property in each alternative") {
            Exports.of(UNION).written("Shape") shouldBe json(SHAPE_EXPORTED)
        }

        test("allows every schema that extends the one a reference names") {
            val exports = Exports.of(FAMILY)
            exports.of("Shelter").definitions shouldContainExactly listOf("Cat", "Dog", PET, "Pet+any")

            exports.definition("Pet+any") shouldBe json(FAMILY_EXPORTED)
        }

        test("tells the members apart when a value is checked") {
            val schema = Exports.of(FAMILY).compiled("Shelter")

            schema.validate(json("""{"star": {"kind": "tiger", "lives": 9}}""")).isValid shouldBe true
            schema.validate(json("""{"star": {"kind": "cat", "lives": "many"}}""")).isValid shouldBe false
            schema.validate(json("""{"star": {"kind": "Fish"}}""")).isValid shouldBe false
        }

        test("that maps to no schema is refused, and only for the schemas that lead to it") {
            val document = readable31(Exports.textOf(BROKEN_UNION))
            val exports = Exports(document, SchemaUse.Input)
            val refusal = exports.of("Bag").refusals.single()

            refusal.message shouldBe """The discriminator maps "round" to no schema"""
            refusal.location.shouldNotBeNull()
            exports.of(STONE).refusals.shouldBeEmpty()
        }
    }

    context("a merge patch") {
        test("requires nothing and removes a property with null") {
            val exports = Exports.of(PATCHED, SchemaUse.Patch)

            exports.written(PET) shouldBe json(PET_PATCHED)
        }

        test("replaces a list whole, so its items keep what they require") {
            val exports = Exports.of(PATCHED, SchemaUse.Patch)
            exports.of(PET).definitions shouldContainExactly listOf("Home+patch", "Tag")

            exports.definition("Tag").toString() shouldContain """"required":["label"]"""
            exports.definition("Home+patch").toString() shouldNotContain "required"
        }
    }

    context("what JSON Schema on its own cannot express") {
        test("a dynamic reference is refused with its place") {
            val exports = Exports.of($$"Pet: {$dynamicRef: '#pet', $dynamicAnchor: pet}")
            val refusal = exports.of(PET).refusals.single()

            refusal.message shouldBe """The schema holds the dynamic reference "#pet""""
            refusal.toString() shouldBe "ExportRefusal(${refusal.message})"
        }
    }

    context("every document of the corpus") {
        (Corpus.openApiNames - unreadable).forEach { name ->
            test("$name is written as schemas that stand alone, whatever they are used for") {
                val reading = OpenApi.reader().read(Corpus.openApi(name))
                val document = reading.document()
                val components = document.components
                val names = components?.schemas.orEmpty().keys

                SchemaUse.entries.forEach { use ->
                    val exports = Exports(document, use)
                    names.forEach { schema ->
                        exports.of(schema).refusals.shouldBeEmpty()
                        val _ = exports.compiled(schema)
                    }
                }
            }
        }
    }
})
