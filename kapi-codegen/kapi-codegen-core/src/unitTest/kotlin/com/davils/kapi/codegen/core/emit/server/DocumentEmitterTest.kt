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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kapi.codegen.core.GeneratedFile
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.GeneratedServices
import com.davils.kapi.codegen.core.fixture.Golden
import com.davils.kapi.codegen.core.fixture.KotlinCompilation
import com.davils.kapi.codegen.core.fixture.OK
import com.davils.kapi.codegen.core.fixture.documentGenerationOf
import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.fixture.get
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.readWith
import com.davils.kapi.codegen.core.fixture.serverFilesOf
import com.davils.kapi.codegen.core.fixture.serverGenerationOf
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.runtime.server.operation.ApiDocument
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val HOLDER: String = "server/PetstoreDocument.kt"

private const val DOCUMENT: String = "document"

private const val PETS: String = "PetstorePets"

private const val DEFAULT: String = "PetstoreDefault"

private const val SERVICE: String = "Service"

private const val LIMIT: String = "#/components/parameters/limit"

private const val PATHS: String = "paths"

private const val MANY: Int = 1_500

private const val CONSTANT_BYTES: Int = 65_535

private const val REPEATED: Int = 20

private const val TAGS: Int = 30

private val untold: List<String> =
    listOf("internal.example.com", "ever published", "x-", "dropPets", "hidden", "Unused", "/work")

private val petFile: DocumentUri = DocumentUri("file:/work/specs/schemas/pet.yaml")

private fun Generation.files(): List<GeneratedFile> = shouldBeInstanceOf<Generation.Generated>().files

private fun textOf(files: List<GeneratedFile>): String {
    val holder = files.first { file -> file.path.endsWith(HOLDER) }
    return holder.content
}

private fun Routes.names(): Set<String> = operations.map(Operation::name).toSet()

private suspend fun documentOf(files: List<GeneratedFile>): ApiDocument = KotlinCompilation.loaded(files) { loader ->
    val routes = GeneratedServices(loader).routes(group = DEFAULT, kind = SERVICE)
    val document = routes.document.shouldNotBeNull()
    document.reducedTo(routes.names())
    document
}

private fun paths(document: JsonObject): JsonObject = document.getValue(PATHS).jsonObject

private fun JsonObject.text(name: String): String {
    val value = getValue(name).jsonPrimitive
    return value.content
}

class DocumentEmitterTest : FunSpec({
    context("the document of a generated server") {
        test("is offered by every group as one instance and reduced to what is mounted") {
            KotlinCompilation.loaded(Golden.generated(DOCUMENT).files) { loader ->
                val services = GeneratedServices(loader)
                val pets = services.routes(group = PETS, kind = SERVICE)
                val owners = services.routes(group = DEFAULT, kind = SERVICE)
                val document = pets.document.shouldNotBeNull()
                val reduced = document.reducedTo(pets.names())
                val info = reduced.getValue("info").jsonObject

                owners.document shouldBeSameInstanceAs document
                document.name shouldBe "Petstore"
                document.version shouldBe "1.2.0"
                paths(reduced).keys shouldBe setOf("/pets")
                info.text("title") shouldBe "Documented · ♢ \${title} \"quoted\""
                info.text("description") shouldBe "First line\nsecond line \u2028 \uD83D\uDE3A"
                document.reducedTo(setOf("listOwners")).keys shouldBe setOf("openapi", "info", PATHS)
            }
        }

        test("tells nothing of servers, extensions, ignored operations, unused components and files") {
            val text = textOf(Golden.generated(DOCUMENT).files)

            untold.forEach { told -> text shouldNotContain told }
        }

        test("reads back as a document without an error") {
            val reduced = KotlinCompilation.loaded(Golden.generated(DOCUMENT).files) { loader ->
                val routes = GeneratedServices(loader).routes(group = PETS, kind = SERVICE)
                val document = routes.document.shouldNotBeNull()
                document.reducedTo(setOf("listPets", "listOwners"))
            }
            val reading = OpenApi.reader().read(Source.Text(reduced.toString(), petFile))

            val read = reading.shouldBeInstanceOf<Reading.Read>()
            read.document.servers.shouldBeEmpty()
        }

        test("holds the parts of a document split over files") {
            val limit = "limit: {name: limit, in: query, schema: {type: integer, format: int32}}"
            val item = listOf(
                "openapi: 3.1.0",
                "info: {title: Never published, version: 9.9.9}",
                "components:",
                "  parameters: {$limit}",
                "  pathItems: {Pets: {get: {operationId: showPet, parameters: [{\$ref: '$LIMIT'}], $OK}}}",
            )
            val lines = paths("/pets: {\$ref: 'schemas/pet.yaml#/components/pathItems/Pets'}")
            val reading = readWith(mapOf(petFile to item.joinToString("\n")), lines)
            val generator = generator { artifacts = setOf(Artifact.Models, Artifact.Server, Artifact.Document) }
            val text = textOf(generator.generate(reading.document, reading.sources).files())

            text shouldContain LIMIT
            text shouldNotContain "ever published"
            text shouldNotContain "pet.yaml"
            text shouldNotContain "file:"
        }
    }

    context("a large document") {
        val description = "\uD83D\uDE3A♢·\$".repeat(REPEATED)
        val operations = List(MANY) { index ->
            val told = "tags: [t${index % TAGS}], description: '$description'"
            "  /pets$index: {get: {operationId: list$index, $told, $OK}}"
        }

        test("is split below the limit of a constant and joined unchanged") {
            val files = documentGenerationOf(listOf("paths:") + operations).files()
            val needed = files.filter { file -> file.path.endsWith(HOLDER) }
            val document = KotlinCompilation.loaded(needed) { loader ->
                val holder = loader.loadClass("com.example.petstore.server.PetstoreDocument")
                val instance = holder.getField("INSTANCE").get(null)
                holder.getMethod("getDocument").invoke(instance) as ApiDocument
            }
            val kept = paths(document.reducedTo(setOf("list0", "list${MANY - 1}")))
            val last = kept.getValue("/pets${MANY - 1}").jsonObject
            val operation = last.getValue("get").jsonObject

            textOf(files).length shouldBeGreaterThan CONSTANT_BYTES * 2
            kept.size shouldBe 2
            operation.text("description") shouldBe description
        }
    }

    context("the option") {
        test("adds one file, and nothing without it") {
            val lines = get("operationId: listPets")
            val without = serverFilesOf(lines)
            val files = documentGenerationOf(lines).files()
            val with = files.map { file -> file.path.substringAfter("petstore/") }

            with.toSet() - without.toSet() shouldBe setOf(HOLDER)
            with shouldContain HOLDER
        }

        test("writes no document without an operation") {
            val lines = listOf("components: {schemas: {Pet: {type: string}}}")

            val files = documentGenerationOf(lines).files()

            files.none { file -> file.path.endsWith(HOLDER) } shouldBe true
        }

        test("leaves the receivers of a document without one") {
            val hooks = listOf("webhooks: {petAdded: {post: {operationId: petAdded, $OK}}}")
            val lines = get("operationId: listPets") + hooks
            val generation = serverGenerationOf(lines) {
                artifacts = setOf(Artifact.Models, Artifact.Server, Artifact.Receivers, Artifact.Document)
            }
            val text = textOf(generation.files())

            text shouldNotContain "petAdded"
            val receivers = generation.files().filter { file -> "/webhook/" in file.path }
            receivers.forEach { file -> file.content shouldNotContain "PetstoreDocument" }
        }

        test("yields the same bytes for the same document") {
            textOf(Golden.generated(DOCUMENT).files) shouldBe textOf(Golden.generated(DOCUMENT).files)
        }
    }

    context("an operation named like the document of the routes") {
        val lines = get("operationId: document")

        test("compiles and is served with the option and without it") {
            documentOf(documentGenerationOf(lines).files()).name shouldBe "Petstore"
            KotlinCompilation.loaded(serverGenerationOf(lines).files()) { loader ->
                val routes = GeneratedServices(loader).routes(group = DEFAULT, kind = SERVICE)
                routes.document.shouldBeNull()
            }
        }
    }
})
