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

import com.davils.kapi.spec.openapi.DocumentBuilder
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.fixture.Bundled
import com.davils.kapi.spec.openapi.fixture.LIST_PETS
import com.davils.kapi.spec.openapi.fixture.PET
import com.davils.kapi.spec.openapi.fixture.document
import com.davils.kapi.spec.openapi.fixture.document31
import com.davils.kapi.spec.openapi.fixture.document32
import com.davils.kapi.spec.openapi.fixture.head30
import com.davils.kapi.spec.openapi.fixture.readable31
import com.davils.kapi.spec.openapi.fixture.reading
import com.davils.kapi.spec.openapi.model.info.Tag
import com.davils.kapi.spec.testing.Corpus
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.Json

private const val PATHS: String = "paths"

private const val PETS: String = "/pets"

private const val SECURITY: String = "security"

private const val SECRET: String = "secret"

private val unreadable: Set<String> = setOf("hostile", "response-links")

private const val SECRETS: String = $$"""# secret comment
x-root: secret
servers: [{url: 'https://secret.example.com'}]
webhooks: {secretHook: {post: {responses: {'200': {description: ok}}}}}
paths:
  /pets:
    x-path: secret
    servers: [{url: 'https://secret.example.com'}]
    get:
      operationId: listPets
      x-operation: secret
      servers: [{url: 'https://secret.example.com'}]
      responses:
        '200':
          description: ok
          links: {secretLink: {operationId: listPets}}
          content:
            application/json:
              schema:
                $id: https://secret.example.com/pet
                $anchor: secretAnchor
                $dynamicAnchor: secretDynamic
                $comment: secret
                unknownSecret: secret
                x-schema: secret
                type: object
                $defs: {secretDefinition: {type: string}}
"""

private const val UNNAMED: String = $$"""tags: [{name: pets}, {name: hidden}]
paths:
  /pets:
    summary: Hidden too
    description: Hidden too
    get:
      operationId: listPets
      tags: [pets]
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Pet'}}}}
    delete:
      operationId: hiddenDrop
      tags: [hidden]
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Hidden'}}}}
  /hidden:
    get: {operationId: hiddenGet, responses: {'200': {description: ok}}}
components:
  schemas: {Pet: {type: string}, Hidden: {type: string}, Unused: {type: string}}
"""

private const val LINKED: String = """externalDocs: {url: 'file:///home/someone/docs'}
tags: [{name: pets, externalDocs: {url: ./local.md}}, {name: web, externalDocs: {url: 'HTTPS://a.b'}}]
paths:
  /pets:
    get: {operationId: listPets, tags: [pets, web, undeclared], responses: {'200': {description: ok}}}
"""

private const val SCHEMES: String = """components:
  securitySchemes:
    key: {type: apiKey, name: X-Key, in: header}
    basic: {type: http, scheme: basic}
"""

private const val INHERITED: String = """security: [{key: []}]
paths:
  /pets:
    get: {operationId: listPets, responses: {'200': {description: ok}}}
    post: {operationId: addPet, security: [{basic: []}], responses: {'200': {description: ok}}}
    put: {operationId: openPet, security: [], responses: {'200': {description: ok}}}
"""

private const val ADDRESSED: String = """paths:
  /pets:
    get:
      operationId: listPets
      security: [{'#/components/securitySchemes/key': []}]
      responses: {'200': {description: ok}}
"""

private const val SWAGGER: String = $$"""swagger: '2.0'
info: {title: Petstore, version: 1.0.0, contact: {name: Davils}, license: {name: MIT}}
host: secret.example.com
basePath: /v1
schemes: [https]
paths:
  /pets:
    get:
      operationId: listPets
      produces: [application/json]
      responses: {'200': {description: ok, schema: {$ref: '#/definitions/Pet'}}}
definitions: {Pet: {type: string}}
"""

private const val OLDER: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Pet'}}}}
components: {schemas: {Pet: {type: string, nullable: true}}}
"""

private const val CURRENT: String = $$"""$self: https://secret.example.com/api
tags: [{name: cats, parent: pets}, {name: pets}, {name: other}]
paths:
  /pets:
    query: {operationId: findPets, tags: [cats], responses: {'200': {description: ok}}}
    additionalOperations:
      COPY: {operationId: copyPets, tags: [cats], responses: {'200': {description: ok}}}
"""

private const val DYNAMIC: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      responses:
        '200':
          description: ok
          content: {application/json: {schema: {$dynamicRef: '#node', $dynamicAnchor: node}}}
"""

private const val MISSING: String = $$"""paths:
  /pets:
    get:
      operationId: listPets
      security: [{missing: []}]
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Missing'}}}}
    post:
      operationId: addPet
      responses:
        '200': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Pet'}}}}
components:
  schemas:
    Pet:
      type: object
      oneOf: [{type: object}]
      discriminator: {propertyName: kind, mapping: {cat: '#/components/schemas/Gone', dog: ' : '}}
"""

private const val NUMBERED: String = """paths:
  /pets:
    get:
      operationId: listPets
      parameters: [{name: limit, in: query, schema: {type: number, maximum: 1.50e2}}]
      responses: {'200': {description: ok}}
"""

class DocumentBundleTest : FunSpec({
    context("what a bundle leaves out") {
        test("is every server, extension, comment, webhook, link and identifier of a schema") {
            val bundle = Bundled(document31(SECRETS))

            bundle.text.lowercase() shouldNotContain SECRET
            bundle.text shouldNotContain "memory:"
            bundle.readBack().servers.shouldBeEmpty()
        }

        test("is every operation that is not named, with its components and tags and what tells of its path") {
            val bundle = Bundled(document31(UNNAMED), setOf(LIST_PETS))

            bundle.text.lowercase() shouldNotContain "hidden"
            bundle.schemas() shouldContainExactly setOf("Pet")
            bundle.placeOf(LIST_PETS) shouldContainExactly listOf(PETS, "get")
            bundle.usesOf(LIST_PETS) shouldContainExactly listOf(PET, "tags/pets")
        }

        test("is a link to documentation that is no web address") {
            val bundle = Bundled(document31(LINKED))

            bundle.at("externalDocs").shouldBeNull()
            bundle.text shouldNotContain "local.md"
            bundle.text shouldContain "HTTPS://a.b"
            bundle.text shouldContain "undeclared"
        }
    }

    context("security") {
        test("of the document is written at the operations that have none of their own") {
            val bundle = Bundled(document31(INHERITED + "\n" + SCHEMES))

            bundle.at(SECURITY).shouldBeNull()
            bundle.at(PATHS, PETS, "get", SECURITY) shouldBe Json.parseToJsonElement("""[{"key":[]}]""")
            bundle.at(PATHS, PETS, "put", SECURITY) shouldBe Json.parseToJsonElement("[]")
            bundle.usesOf(LIST_PETS) shouldContainExactly listOf("securitySchemes/key")
            bundle.usesOf("addPet") shouldContainExactly listOf("securitySchemes/basic")
            bundle.usesOf("openPet").shouldBeEmpty()
        }

        test("named by an address in OpenAPI 3.2 is named by its component") {
            val bundle = Bundled(document32(ADDRESSED + "\n" + SCHEMES))

            bundle.at(PATHS, PETS, "get", SECURITY) shouldBe Json.parseToJsonElement("""[{"key":[]}]""")
        }
    }

    context("every document of the corpus") {
        (Corpus.openApiNames - unreadable).forEach { name ->
            test("$name reads back as a document without an error") {
                val reading = OpenApi.reader().read(Corpus.openApi(name))
                val document = reading.document()
                val read = Bundled(document).readBack()
                val served = document.paths?.items.orEmpty()
                val written = read.paths?.items.orEmpty()

                written.keys shouldBe served.keys
                read.webhooks.keys.shouldBeEmpty()
            }
        }
    }

    context("every version") {
        test("Swagger 2.0 is embedded as the OpenAPI document it is read as") {
            val bundle = Bundled(reading(SWAGGER.lines()).document())

            bundle.schemas() shouldContainExactly setOf("Pet")
            bundle.text shouldNotContain SECRET
            bundle.text shouldNotContain "swagger"
            bundle.readBack()
        }

        test("OpenAPI 3.0 stays OpenAPI 3.0") {
            val bundle = Bundled(reading(head30.dropLast(1) + OLDER.lines()).document())

            bundle.readBack().version.literal shouldBe "3.0.3"
            bundle.text shouldContain """"nullable":true"""
        }

        test("OpenAPI 3.2 keeps its own methods and the parents of its tags") {
            val bundle = Bundled(document32(CURRENT))

            bundle.text shouldNotContain SECRET
            bundle.placeOf("copyPets") shouldContainExactly listOf(PETS, "additionalOperations", "COPY")
            bundle.usesOf("copyPets") shouldContainExactly listOf("tags/cats")
            bundle.usesOfComponent("tags/cats") shouldContainExactly listOf("tags/pets")
            bundle.readBack().tags.map(Tag::name) shouldContainExactly listOf("cats", "pets")
        }
    }

    context("what cannot be written faithfully is refused") {
        test("such as a dynamic reference") {
            val refusals = Bundled(document31(DYNAMIC)).refusals

            refusals.single() shouldContain "dynamic reference"
        }

        test("such as a reference, a scheme or a mapping that leads to nothing") {
            val refusals = Bundled(readable31(MISSING)).refusals.joinToString("\n")

            refusals shouldContain "leads to nothing"
            refusals shouldContain "is not declared"
            refusals shouldContain "Gone"
            refusals shouldContain """" : """"
        }
    }

    context("the text") {
        test("is the same for the same document and keeps a number as it is written") {
            val bundle = Bundled(document31(NUMBERED))

            bundle.text shouldBe Bundled(document31(NUMBERED)).text
            bundle.text shouldContain """"maximum":1.50e2"""
        }

        test("holds no components where none is used") {
            val bundle = Bundled(document31(NUMBERED))

            bundle.at("components").shouldBeNull()
        }

        test("of a document without paths has none") {
            Bundled(DocumentBuilder().build()).at(PATHS) shouldBe Json.parseToJsonElement("{}")
        }
    }
})
