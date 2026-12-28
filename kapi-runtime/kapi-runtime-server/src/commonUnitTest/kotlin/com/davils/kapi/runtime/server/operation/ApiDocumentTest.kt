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

package com.davils.kapi.runtime.server.operation

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val PART: Int = 7

private const val LIST_PETS: String = "listPets"

private const val LIST_OWNERS: String = "listOwners"

private const val PATHS: String = "paths"

private const val PETS: String = "/pets"

private const val PARAMETERS: String = "parameters"

private const val ADDITIONAL: String = "additionalOperations"

private const val COMPONENTS: String = "components"

private const val SCHEMAS: String = "schemas"

private const val API: String = "Petstore"

private const val VERSION: String = "1.0.0"

private const val MANY: Int = 5_000

private const val TEXT: String = $$"""{
  "document": {
    "openapi": "3.2.0",
    "info": {"title": "Pets", "version": "1.0.0"},
    "tags": [{"name": "cats", "parent": "pets"}, {"name": "pets"}, {"name": "hidden"}],
    "paths": {
      "/pets": {
        "summary": "all",
        "description": "all",
        "parameters": [{"$ref": "#/components/parameters/limit"}],
        "get": {"operationId": "listPets"},
        "delete": {"operationId": "hiddenDrop"},
        "additionalOperations": {"COPY": {"operationId": "copyPets"}, "MOVE": {"operationId": "movePets"}}
      },
      "/owners": {"description": "owners", "get": {"operationId": "listOwners"}}
    },
    "components": {
      "schemas": {"Hidden": {}, "Owner": {}, "Pet": {}},
      "parameters": {"limit": {}},
      "securitySchemes": {"key": {}}
    }
  },
  "operations": {
    "listPets": {"place": ["/pets", "get"], "uses": ["parameters/limit", "schemas/Pet", "tags/cats"]},
    "hiddenDrop": {"place": ["/pets", "delete"], "uses": ["schemas/Hidden", "tags/hidden"]},
    "copyPets": {"place": ["/pets", "additionalOperations", "COPY"], "uses": ["parameters/limit"]},
    "movePets": {"place": ["/pets", "additionalOperations", "MOVE"], "uses": []},
    "listOwners": {"place": ["/owners", "get"], "uses": ["securitySchemes/key"]}
  },
  "uses": {"schemas/Pet": ["schemas/Owner"], "schemas/Owner": ["schemas/Pet"], "tags/cats": ["tags/pets"]}
}
"""

private val all: Set<String> = setOf(LIST_PETS, "hiddenDrop", "copyPets", "movePets", LIST_OWNERS)

private fun documentOf(text: String): ApiDocument =
    ApiDocument(name = API, version = VERSION, content = { text.chunked(PART) })

private fun reduced(vararg names: String): JsonObject = documentOf(TEXT).reducedTo(names.toSet())

private fun JsonObject.at(vararg names: String): JsonObject =
    names.fold(this) { parent, name -> parent.getValue(name).jsonObject }

class ApiDocumentTest : FunSpec({
    context("a document reduced to operations") {
        test("is the whole document with all of them") {
            val envelope = Json.parseToJsonElement(TEXT).jsonObject

            documentOf(TEXT).reducedTo(all) shouldBe envelope.getValue("document")
        }

        test("keeps their paths and methods and tells nothing of the others") {
            val document = reduced(LIST_PETS)

            document.at(PATHS).keys shouldContainExactly setOf(PETS)
            document.at(PATHS, PETS).keys shouldContainExactly setOf(PARAMETERS, "get")
            document.toString() shouldNotContain "idden"
        }

        test("keeps the summary and the description of a path with all of its operations") {
            val document = reduced(LIST_OWNERS)

            document.at(PATHS, "/owners").keys shouldContainExactly setOf("description", "get")
        }

        test("keeps the methods of its own the operations have") {
            val document = reduced("copyPets")

            document.at(PATHS, PETS).keys shouldContainExactly setOf(PARAMETERS, ADDITIONAL)
            document.at(PATHS, PETS, ADDITIONAL).keys shouldContainExactly setOf("COPY")
        }

        test("keeps the components and tags they lead to, through a circle too") {
            val document = reduced(LIST_PETS)

            document.at(COMPONENTS).keys shouldContainExactly setOf(SCHEMAS, PARAMETERS)
            document.at(COMPONENTS, SCHEMAS).keys shouldContainExactly setOf("Owner", "Pet")
            document.getValue("tags") shouldBe
                Json.parseToJsonElement("""[{"name":"cats","parent":"pets"},{"name":"pets"}]""")
        }

        test("keeps a security scheme with the operations that need it alone") {
            reduced(LIST_OWNERS).at(COMPONENTS).keys shouldContainExactly setOf("securitySchemes")
            reduced(LIST_PETS).toString() shouldNotContain "securitySchemes"
        }

        test("has no components and no tags where none is left") {
            reduced("movePets").keys shouldContainExactly setOf("openapi", "info", PATHS)
        }

        test("has empty paths without an operation") {
            reduced().toString() shouldBe
                """{"openapi":"3.2.0","info":{"title":"Pets","version":"1.0.0"},"paths":{}}"""
        }

        test("reads the same whatever the order of the names") {
            val one = reduced(LIST_PETS, LIST_OWNERS).toString()

            reduced(LIST_OWNERS, LIST_PETS).toString() shouldBe one
        }

        test("follows a long chain of components") {
            val names = List(MANY) { index -> "S$index" }
            val schemas = names.joinToString { name -> """"$name":{}""" }
            val uses = names.zipWithNext().joinToString { [one, next] -> """"schemas/$one":["schemas/$next"]""" }
            val document = """{"paths":{"/a":{"get":{}}},"components":{"schemas":{$schemas}}}"""
            val operations = """{"a":{"place":["/a","get"],"uses":["schemas/S0"]}}"""
            val chained = """{"document":$document,"operations":$operations,"uses":{$uses}}"""
            val reduced = documentOf(chained).reducedTo(setOf("a"))

            reduced.at(COMPONENTS, SCHEMAS).size shouldBe MANY
        }
    }

    context("a name that is no operation") {
        test("is refused and named, escaped") {
            val failure = shouldThrow<IllegalArgumentException> { reduced(LIST_PETS, "drop\nPets") }

            failure.message.orEmpty() shouldContain API
            failure.message.orEmpty() shouldNotContain "\n"
            failure.message.orEmpty() shouldNotContain LIST_PETS
        }

        test("is refused among many without naming them all") {
            val names = List(MANY) { index -> "unknown$index" }
            val failure = shouldThrow<IllegalArgumentException> { documentOf(TEXT).reducedTo(names.toSet()) }

            failure.message.orEmpty() shouldContain "$MANY names"
            failure.message.orEmpty() shouldNotContain "unknown8"
        }
    }

    context("the text") {
        test("is decoded when the document is reduced and never before") {
            val calls = mutableListOf<String>()
            val document = ApiDocument(name = API, version = VERSION) {
                calls += "decoded"
                listOf(TEXT)
            }
            document.toString() shouldBe "ApiDocument(Petstore, 1.0.0)"
            calls.size shouldBe 0

            document.reducedTo(emptySet())
            document.reducedTo(emptySet())

            calls.size shouldBe 2
        }

        test("the generator did not write is refused") {
            val broken = listOf(
                "",
                "[]",
                """{"document":{}}""",
                """{"document":{},"operations":{"a":{"place":["/a"],"uses":[]}},"uses":{}}""",
            )

            broken.forEach { written ->
                shouldThrow<IllegalArgumentException> { documentOf(written).reducedTo(emptySet()) }
            }
        }

        test("may hold members a later generator adds") {
            val later = """{"later":1,"document":{"openapi":"3.1.0"},"operations":{},"uses":{}}"""

            val reduced = documentOf(later).reducedTo(emptySet())

            reduced.toString() shouldBe """{"openapi":"3.1.0"}"""
        }
    }

    context("routes") {
        test("have no document unless they say so") {
            val routes = object : Routes {
                override val operations: List<Operation> = emptyList()
            }

            routes.document.shouldBeNull()
        }
    }
})
