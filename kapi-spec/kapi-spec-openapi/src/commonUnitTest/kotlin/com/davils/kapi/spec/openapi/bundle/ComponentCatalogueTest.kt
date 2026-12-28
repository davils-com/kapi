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

package com.davils.kapi.spec.openapi.bundle

import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.openapi.DocumentBuilder
import com.davils.kapi.spec.openapi.fixture.Bundled
import com.davils.kapi.spec.openapi.fixture.LIST_PETS
import com.davils.kapi.spec.openapi.fixture.PET
import com.davils.kapi.spec.openapi.fixture.document
import com.davils.kapi.spec.openapi.fixture.document31
import com.davils.kapi.spec.openapi.fixture.document32
import com.davils.kapi.spec.openapi.fixture.head30
import com.davils.kapi.spec.openapi.fixture.readable31
import com.davils.kapi.spec.openapi.fixture.readingWith
import com.davils.kapi.spec.openapi.model.component.ComponentsBuilder
import com.davils.kapi.spec.openapi.model.schema.DiscriminatorBuilder
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinitionBuilder
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private val partsFile: DocumentUri = DocumentUri("memory:/api/schemas/pet.yaml")

private const val CAT: String = "#/components/schemas/Cat"

private const val COMPONENTS: String = "components"

private const val SCHEMAS: String = "schemas"

private const val PARAMETER_SECTION: String = "parameters"

private const val CIRCLE: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Pet'}}}}
components:
  schemas:
    Pet: {type: object, properties: {owner: {$ref: '#/components/schemas/Owner'}}}
    Owner: {type: object, properties: {pets: {type: array, items: {$ref: '#/components/schemas/Pet'}}}}
    Self: {type: object, properties: {next: {$ref: '#/components/schemas/Self'}}}
"""

private const val EXAMPLE_ONLY: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200':
          description: ok
          content:
            application/json: {schema: {type: object}, example: {$ref: '#/components/schemas/Pet'}}
components: {schemas: {Pet: {type: string}}}
"""

private const val INVALID_NAME: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/My%20Pet'}}}}
components: {schemas: {My Pet: {type: string}, My_Pet: {type: integer}}}
"""

private const val MAPPED: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Pet'}}}}
components:
  schemas:
    Pet:
      type: object
      required: [kind]
      properties: {kind: {type: string}}
      discriminator: {propertyName: kind, mapping: {cat: Cat, bird: '#/components/schemas/Bird'}}
    Cat: {type: object}
    Bird: {type: object}
    Dog: {allOf: [{$ref: '#/components/schemas/Pet'}]}
    Puppy: {allOf: [{$ref: '#/components/schemas/Dog'}, {type: object}]}
    Stone: {allOf: [{$ref: '#/components/schemas/Bird'}]}
"""

private const val ADDRESSED: String = $$"""$self: https://api.example.com/pets.yaml
paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Pet'}}}}
components:
  schemas:
    Pet:
      type: object
      required: [kind]
      properties: {kind: {type: string}}
      oneOf: [{$ref: '#/components/schemas/Cat'}, {$ref: '#/components/schemas/Dog'}]
      discriminator:
        propertyName: kind
        mapping: {cat: 'pets.yaml#/components/schemas/Cat', dog: '#/components/schemas/Dog'}
        defaultMapping: Dog
    Cat: {type: object}
    Dog: {type: object}
"""

private const val FOREIGN_UNION: String = $$"""type: object
required: [kind]
properties: {kind: {type: string}}
discriminator: {propertyName: kind, mapping: {cat: '#/$defs/Cat', dog: 'pet.yaml#/$defs/Dog'}}
oneOf: [{$ref: '#/$defs/Cat'}, {$ref: '#/$defs/Dog'}]
$defs: {Cat: {type: object}, Dog: {type: object}}
"""

private const val FOREIGN_UNION_USED: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: 'schemas/pet.yaml'}}}}
components: {schemas: {Bird: {allOf: [{$ref: schemas/pet.yaml}]}}}
"""

private const val NESTED: String = $$"""type: object
properties: {owner: {$ref: '#/$defs/Owner'}, next: {$ref: 'pet.yaml'}}
$defs: {Owner: {type: string}}
"""

private const val NESTED_USED: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: 'schemas/pet.yaml'}}}}
components: {schemas: {pet: {type: integer}}}
"""

private const val LOOPED: String = $$"""type: object
properties: {next: {$ref: 'pet.yaml'}}
"""

private const val ALIASED: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: 'schemas/pet.yaml'}}}}
components:
  schemas:
    Pet: {$ref: schemas/pet.yaml}
    Told: {$ref: schemas/pet.yaml, description: told}
"""

private const val PARAMETERS: String = """limit: {name: limit, in: query, schema: {type: integer}}
page: {name: page, in: query, schema: {type: integer}}
sort: {name: sort, in: query, schema: {type: string}}
"""

private const val PARAMETERS_USED: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      parameters:
        - {$ref: '#/components/parameters/Limit'}
        - {$ref: '#/components/parameters/Page'}
        - {$ref: '#/components/parameters/Sort'}
      responses: {'200': {description: ok}}
components:
  parameters:
    Limit: {$ref: 'schemas/pet.yaml#/limit'}
    Page: {$ref: 'schemas/pet.yaml#/page', description: told}
    Sort: {$ref: 'schemas/pet.yaml#/sort', summary: told}
"""

private const val PATH_ITEM: String = $$"""get:
  operationId: listPets
  parameters: [{$ref: '#/x-parts/limit'}]
  responses: {'200': {description: ok}}
x-parts: {limit: {name: limit, in: query, schema: {type: integer}}}
"""

private const val CALLBACK: String = $$"""paths:
  /pets:
    post:
      operationId: addPet
      callbacks: {told: {'{$request.body#/url}': {$ref: schemas/pet.yaml}}}
      responses: {'200': {description: ok}}
"""

private const val KINDS: String = $$"""paths:
  /pets:
    post:
      operationId: listPets
      security: [{Key: []}]
      parameters: [{$ref: '#/components/parameters/Limit'}]
      requestBody: {$ref: '#/components/requestBodies/Pet'}
      responses: {'200': {$ref: '#/components/responses/Pet'}}
      callbacks: {told: {$ref: '#/components/callbacks/Told'}}
components:
  schemas: {Pet: {type: string}}
  responses:
    Pet:
      description: ok
      headers: {X-Rate: {$ref: '#/components/headers/Rate'}}
      content: {application/json: {$ref: '#/components/mediaTypes/Pet'}}
  parameters: {Limit: {name: limit, in: query, schema: {type: integer}}}
  examples: {Rex: {value: Rex}}
  requestBodies: {Pet: {content: {application/json: {$ref: '#/components/mediaTypes/Pet'}}}}
  headers: {Rate: {schema: {type: integer}}}
  securitySchemes: {Key: {type: apiKey, name: X-Key, in: header}}
  callbacks: {Told: {'{$request.body#/url}': {$ref: '#/components/pathItems/Told'}}}
  pathItems: {Told: {post: {responses: {'200': {description: ok}}}}}
  mediaTypes:
    Pet: {schema: {$ref: '#/components/schemas/Pet'}, examples: {rex: {$ref: '#/components/examples/Rex'}}}
"""

private const val DANGLING: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Pet'}}}}
components: {schemas: {Pet: {$ref: '#/components/schemas/Missing'}}}
"""

private fun mappingOf(bundle: Bundled, name: String): JsonElement? =
    bundle.at(COMPONENTS, SCHEMAS, name, "discriminator", "mapping")

class ComponentCatalogueTest : FunSpec({
    context("the components of a bundle") {
        test("follow references in a circle once and record what each uses") {
            val bundle = Bundled(document31(CIRCLE))

            bundle.schemas() shouldContainExactly setOf("Owner", "Pet")
            bundle.usesOf(LIST_PETS) shouldContainExactly listOf(PET)
            bundle.usesOfComponent(PET) shouldContainExactly listOf("schemas/Owner")
            bundle.usesOfComponent("schemas/Owner") shouldContainExactly listOf(PET)
            bundle.readBack()
        }

        test("hold no schema that only an example names") {
            val bundle = Bundled(document31(EXAMPLE_ONLY))

            bundle.schemas().shouldBeEmpty()
        }

        test("get a valid name where the document was read with an invalid one") {
            val bundle = Bundled(readable31(INVALID_NAME))

            bundle.schemas() shouldContainExactly setOf("My_Pet_2")
        }
    }

    context("every kind of component") {
        test("is kept and written as it was") {
            val bundle = Bundled(document32(KINDS))
            val sections = bundle.at(COMPONENTS).shouldBeInstanceOf<JsonObject>()

            sections.keys shouldContainExactly setOf(
                SCHEMAS,
                "responses",
                PARAMETER_SECTION,
                "examples",
                "requestBodies",
                "headers",
                "securitySchemes",
                "callbacks",
                "pathItems",
                "mediaTypes",
            )
            bundle.readBack()
        }

        test("that refers to nothing is refused where it is used") {
            val refusals = Bundled(readable31(DANGLING)).refusals

            refusals.single() shouldContain "Missing"
        }
    }

    context("a discriminator") {
        test("of a document that was built finds its schemas") {
            val document = DocumentBuilder()
            val union = SchemaDefinitionBuilder()
            val choice = DiscriminatorBuilder()
            choice.propertyName = "kind"
            choice.mapping["cat"] = CAT
            union.discriminator = choice.build()
            val components = ComponentsBuilder()
            components.schemas["Cat"] = SchemaDefinitionBuilder().build()
            components.schemas["Pet"] = union.build()
            document.components = components.build()
            val built = document.build()
            val catalogue = ComponentCatalogue(built)
            val edition = BundledEdition(built, catalogue) { message, _ -> error(message) }

            edition.targetOf(union.build(), CAT) shouldBe CAT
        }

        test("leads to the schemas it maps to and those that extend it") {
            val bundle = Bundled(document31(MAPPED))

            bundle.schemas() shouldContainExactly setOf("Bird", "Cat", "Dog", "Pet", "Puppy")
            mappingOf(bundle, "Pet") shouldBe Json.parseToJsonElement(
                """{"cat":"#/components/schemas/Cat","bird":"#/components/schemas/Bird"}""",
            )
        }

        test("finds a schema by the address the document gives itself") {
            val bundle = Bundled(document32(ADDRESSED))

            bundle.text shouldNotContain "pets.yaml"
            mappingOf(bundle, "Pet") shouldBe Json.parseToJsonElement(
                """{"cat":"#/components/schemas/Cat","dog":"#/components/schemas/Dog"}""",
            )
            bundle.readBack()
        }

        test("in another file finds the schemas of that file and those that extend it here") {
            val bundle = Bundled(document31(FOREIGN_UNION_USED, mapOf(partsFile to FOREIGN_UNION)))

            bundle.schemas() shouldContainExactly setOf("Bird", "Cat", "Dog", "pet")
            mappingOf(bundle, "pet") shouldBe Json.parseToJsonElement(
                """{"cat":"#/components/schemas/Cat","dog":"#/components/schemas/Dog"}""",
            )
        }
    }

    context("a document split over files") {
        test("becomes one, with what lies elsewhere named after its address") {
            val bundle = Bundled(document31(NESTED_USED, mapOf(partsFile to NESTED)))

            bundle.schemas() shouldContainExactly setOf("Owner", "pet_2")
            bundle.text shouldNotContain ".yaml"
            bundle.readBack()
        }

        test("keeps the name of a component that is nothing but a reference to a file") {
            val bundle = Bundled(document31(ALIASED, mapOf(partsFile to LOOPED)))
            val next = bundle.at(COMPONENTS, SCHEMAS, "Pet", "properties", "next")

            bundle.schemas() shouldContainExactly setOf("Pet")
            next shouldBe Json.parseToJsonElement($$"""{"$ref":"#/components/schemas/Pet"}""")
        }

        test("keeps the names of parameters and what is told beside a reference") {
            val bundle = Bundled(document31(PARAMETERS_USED, mapOf(partsFile to PARAMETERS)))

            bundle.components(PARAMETER_SECTION) shouldContainExactly setOf("Limit", "Page", "Sort", "page", "sort")
            bundle.readBack()
        }

        test("holds a path item of another file in its place") {
            val text = $$"paths: {/pets: {$ref: schemas/pet.yaml}}"
            val bundle = Bundled(document31(text, mapOf(partsFile to PATH_ITEM)))

            bundle.components(PARAMETER_SECTION) shouldContainExactly setOf("limit")
            bundle.text shouldNotContain "x-parts"
            bundle.readBack()
        }

        test("is refused in OpenAPI 3.0 where a callback refers to a path item") {
            val item = "post: {responses: {'200': {description: ok}}}"
            val older = readingWith(mapOf(partsFile to item), head30.dropLast(1) + CALLBACK.lines())
            val current = Bundled(document31(CALLBACK, mapOf(partsFile to item)))

            Bundled(older.document()).refusals.single() shouldContain "path item"
            current.components("pathItems") shouldContainExactly setOf("pet")
            current.readBack()
        }
    }
})
