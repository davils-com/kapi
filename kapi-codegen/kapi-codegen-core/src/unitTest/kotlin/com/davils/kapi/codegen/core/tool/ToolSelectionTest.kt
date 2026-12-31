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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.OK
import com.davils.kapi.codegen.core.fixture.codes
import com.davils.kapi.codegen.core.fixture.messages
import com.davils.kapi.codegen.core.fixture.paths
import com.davils.kapi.codegen.core.fixture.schemas
import com.davils.kapi.codegen.core.fixture.toolGenerationOf
import com.davils.kapi.codegen.core.fixture.toolsOf
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.codegen.core.options.ToolSelection
import com.davils.kapi.codegen.core.options.Visibility
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val STREAM: String = "responses: {'200': {description: ok, content: {text/event-stream: {}}}}"

private val calls: Regex = Regex("""tool\("([^"]+)"""")

private val document: List<String> = paths(
    "/b: {get: {operationId: readB, description: Reads b, $OK}, delete: {operationId: dropB, description: Drops, $OK}}",
    "/a: {post: {operationId: addA, description: Adds a, x-kapi-mcp: true, $OK}}",
    "/c: {get: {operationId: readC, description: Reads c, x-kapi-mcp: false, $OK}}",
    "/d: {get: {operationId: readD, description: Reads d, x-kapi-ignore: true, x-kapi-mcp: true, $OK}}",
) +
    listOf(
        "webhooks:",
        "  told: {post: {operationId: told, description: Tells, x-kapi-mcp: true, $OK}}",
    )

private suspend fun namesOf(selection: ToolSelection): List<String> {
    val found = calls.findAll(toolsOf(document) { toolSelection = selection })
    return found.map { match -> match.groupValues[1] }.toList()
}

class ToolSelectionTest : FunSpec({
    context("the operations that become tools") {
        test("are the marked ones, never a webhook and never an ignored operation") {
            namesOf(ToolSelection.Marked) shouldBe listOf("addA")
        }

        test("are also the reading ones when they are selected, but none that is marked with false") {
            namesOf(ToolSelection.ReadOnly) shouldBe listOf("addA", "readB")
        }

        test("are all of them when they are selected, but none that is marked with false") {
            namesOf(ToolSelection.All) shouldBe listOf("addA", "readB", "dropB")
        }
    }

    context("an operation that cannot be a tool") {
        val lines = paths(
            "/a: {get: {operationId: watchA, description: Watches a, $STREAM}}",
            "/b: {get: {operationId: readB, description: Reads b, $OK}}",
        )

        test("is left out with a warning when only the options select it") {
            val generation = toolGenerationOf(lines) { toolSelection = ToolSelection.All }

            generation.shouldBeInstanceOf<Generation.Generated>()
            generation.codes() shouldBe listOf(CodegenCodes.TOOL_OMITTED)
            generation.messages().single() shouldBe
                "The operation watchA cannot be a tool: its answer is a stream"
        }

        test("refuses the generation when it is marked") {
            val marked = lines.map { line ->
                line.replace(
                    oldValue = "description: Watches a",
                    newValue = "x-kapi-mcp: true",
                )
            }
            val generation = toolGenerationOf(marked)

            generation.shouldBeInstanceOf<Generation.Refused>()
            generation.codes() shouldBe listOf(CodegenCodes.TOOL_UNSUPPORTED)
        }
    }

    context("the tools of a document") {
        test("need no other artifact, whatever the schemas would mean for Kotlin") {
            val colliding = document + schemas(listOf("pet:", "  type: string", "Pet:", "  type: string"))
            val generated = toolGenerationOf(colliding).shouldBeInstanceOf<Generation.Generated>()
            val kotlin = generated.files.map { file -> file.path }.filter { path -> path.endsWith(".kt") }

            kotlin shouldBe listOf("com/example/petstore/tool/PetstoreTools.kt")
        }

        test("are an empty list with a warning when there is none") {
            val none = paths("/b: {get: {operationId: readB, description: Reads b, $OK}}")

            toolGenerationOf(none).codes() shouldBe listOf(CodegenCodes.TOOL_OMITTED)
            toolsOf(none) shouldNotContain "definitions"
        }

        test("are as visible as the options say") {
            toolsOf(document) { visibility = Visibility.Internal } shouldContain "internal object PetstoreTools {"
        }

        test("are not planned when a keyword of the document already has a wrong value") {
            val broken = paths("/b: {get: {operationId: readB, x-kapi-mcp: true, x-kapi-timeout: soon, $OK}}")

            toolGenerationOf(broken).codes() shouldBe listOf(CodegenCodes.EXTENSION_VALUE)
        }

        test("name the selection in the provenance only when they are generated") {
            val chosen = toolGenerationOf(document).shouldBeInstanceOf<Generation.Generated>()
            val all = toolGenerationOf(document) { toolSelection = ToolSelection.All }
            val every = all.shouldBeInstanceOf<Generation.Generated>()
            val models = toolGenerationOf(document) { artifacts = setOf(Artifact.Models) }
            val other = toolGenerationOf(document) {
                artifacts = setOf(Artifact.Models)
                toolSelection = ToolSelection.All
            }

            chosen.provenance shouldNotBe every.provenance
            models shouldBe other
        }
    }
})
