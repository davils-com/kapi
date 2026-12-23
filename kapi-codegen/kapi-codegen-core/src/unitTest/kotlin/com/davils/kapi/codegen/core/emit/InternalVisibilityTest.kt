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

package com.davils.kapi.codegen.core.emit

import com.davils.kapi.codegen.core.GeneratedFile
import com.davils.kapi.codegen.core.GeneratedFileKind
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.Golden
import com.davils.kapi.codegen.core.fixture.KotlinCompilation
import com.davils.kapi.codegen.core.fixture.KotlinStyle
import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.codegen.core.options.Visibility
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val LINE: String = "\n"

private const val RESULT: String = "PetstoreFindPetResult"

private const val RESPONSE: String = "PetstoreFindPetResponse"

private val uri: DocumentUri = DocumentUri("file:/work/specs/petstore.yaml")

private val golden: List<String> = listOf("models", "client", "server", "mocks", "hooks", "hostile", "xml")

private const val REF: String = $$"$ref: '#/components/schemas"

private val document: String = listOf(
    "openapi: 3.2.0",
    "info: {title: Petstore, version: 1.0.0}",
    "paths:",
    "  /pets/{id}:",
    "    get:",
    "      operationId: findPet",
    "      parameters: [{name: id, in: path, required: true, schema: {type: string}}]",
    "      responses:",
    "        '200':",
    "          description: The pet",
    "          content: {application/json: {schema: {$REF/Pet'}}}",
    "        '204': {description: No pet}",
    "        '404': {description: Unknown, content: {application/json: {schema: {$REF/Problem'}}}}",
    "  /events:",
    "    get:",
    "      operationId: watchPets",
    "      responses:",
    "        '200': {description: The events, content: {text/event-stream: {itemSchema: {$REF/Pet'}}}}",
    "        '503': {description: Busy}",
    "components:",
    "  schemas:",
    "    Pet:",
    "      oneOf: [{$REF/Cat'}, {$REF/Dog'}]",
    "      discriminator: {propertyName: kind}",
    "    Cat: {type: object, required: [kind], properties: {kind: {type: string}, mood: {enum: [calm, wild]}}}",
    "    Dog: {type: object, required: [kind], properties: {kind: {type: string}, age: {type: integer}}}",
    "    Problem: {type: object, required: [title], properties: {title: {type: string}}}",
).joinToString(LINE, postfix = LINE)

private suspend fun generated(): List<GeneratedFile> {
    val reading = OpenApi.reader().read(Source.Text(document, uri))
    val read = reading.shouldBeInstanceOf<Reading.Read>()
    val generator = generator {
        artifacts = setOf(Artifact.Models, Artifact.Client, Artifact.Server, Artifact.Mocks)
        visibility = Visibility.Internal
    }
    return generator.generate(read.document, read.sources).shouldBeInstanceOf<Generation.Generated>().files
}

private fun userOf(type: String): GeneratedFile = GeneratedFile(
    path = "com/example/User.kt",
    kind = GeneratedFileKind.Kotlin,
    content = listOf(
        "package com.example",
        "",
        "internal fun nameOf(value: com.example.petstore.operation.$type): String = value.toString()",
        "",
    ).joinToString(LINE),
)

class InternalVisibilityTest : FunSpec({
    context("an internal api whose operations have several responses and a stream of events") {
        test("compiles without a warning and keeps the rules") {
            val files = generated()

            KotlinCompilation.problems(files).joinToString(LINE) shouldBe ""
            KotlinStyle.problems(files).shouldBeEmpty()
        }

        listOf(RESULT, RESPONSE).forEach { type ->
            test("hides the variants of $type from other modules through the type that holds them") {
                val problems = KotlinCompilation.problemsOfUser(library = generated(), user = userOf("$type.Ok"))

                problems.joinToString(LINE) shouldContain "Cannot access 'data class Ok : $type'"
            }
        }
    }

    context("the recorded documents as an internal api") {
        golden.forEach { name ->
            test("$name compile without a warning") {
                val files = Golden.generated(name, Visibility.Internal).files

                KotlinCompilation.problems(files).joinToString(LINE) shouldBe ""
            }
        }
    }
})
