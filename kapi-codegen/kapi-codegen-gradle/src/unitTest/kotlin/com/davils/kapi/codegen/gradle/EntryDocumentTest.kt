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

package com.davils.kapi.codegen.gradle

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.gradle.testkit.runner.TaskOutcome
import java.io.File

private const val GENERATE: String = "kapiGeneratePetstore"

private const val COMPATIBILITY: String = "kapiCompatibilityPetstore"

private const val BUILD_CACHE: String = "--build-cache"

private const val ROOT: String = "src/main/openapi"

private const val GENERATED: String = "build/generated/kapi/petstore/common/kotlin/com/example/petstore"

private const val ENTRY: String = $$"""openapi: 3.1.0
info: {title: Petstore, version: 1.0.0}
paths:
  /pets:
    get:
      operationId: findPet
      parameters:
        - {$ref: 'types.yaml#/Filter'}
      responses:
        '204': {description: Found}
"""

private val isLineBreakAllowed: Boolean = File.separatorChar == '/'

private fun typesWith(parameter: String): String =
    "Filter: {name: $parameter, in: query, required: true, schema: {type: string}}\n"

private fun script(settings: String): String {
    val template = fixture("diagnostics.gradle")
    return template.replace(oldValue = "ACKNOWLEDGEMENTS", newValue = settings)
}

private fun scriptOf(source: String, baseline: String): String {
    val lines = listOf(
        """source = file("$ROOT/$source/petstore.yaml")""",
        """root = file("$ROOT")""",
        """compatibility { baseline = file("$ROOT/$baseline/petstore.yaml") }""",
    )
    return script(lines.joinToString("\n"))
}

private fun Consumer.choose(source: String, baseline: String) {
    write(path = "build.gradle", content = scriptOf(source = source, baseline = baseline))
}

private fun versioned(): Consumer {
    val consumer = Consumer.create()
    val versions = mapOf("v1" to "name", "v2" to "title")
    versions.forEach { [version, parameter] ->
        consumer.write(path = "$ROOT/$version/petstore.yaml", content = ENTRY)
        consumer.write(path = "$ROOT/$version/types.yaml", content = typesWith(parameter))
    }
    return consumer
}

class EntryDocumentTest : FunSpec({
    test("another document with the same name and content is generated anew, with and without the build cache") {
        val consumer = versioned()
        consumer.choose(source = "v1", baseline = "v1")
        consumer.build(GENERATE, BUILD_CACHE)

        consumer.choose(source = "v2", baseline = "v1")
        val result = consumer.build(GENERATE, BUILD_CACHE)

        result.outcomeOf(":$GENERATE") shouldBe TaskOutcome.SUCCESS
        val sources = consumer.files(GENERATED).map { path -> consumer.read("$GENERATED/$path") }
        sources.any { source -> "title: String" in source } shouldBe true
    }

    test("another baseline with the same name and content is compared anew") {
        val consumer = versioned()
        consumer.choose(source = "v2", baseline = "v2")
        consumer.build(COMPATIBILITY)

        consumer.choose(source = "v2", baseline = "v1")
        val result = consumer.fail(COMPATIBILITY)

        result.output shouldContain "does not stay compatible with its baseline"
    }

    test("the name of a referenced file adds no line to the log").config(enabledIf = { isLineBreakAllowed }) {
        val consumer = Consumer.create()
        val entry = ENTRY.replace(oldValue = "types.yaml", newValue = "types%0Aforged.yaml")
        consumer.write(path = "build.gradle", content = script(""))
        consumer.write(path = "$ROOT/petstore.yaml", content = entry)
        consumer.write(path = "$ROOT/types\nforged.yaml", content = "Filter: {name: name, in: query, schema: 1}\n")

        val result = consumer.fail(GENERATE)

        result.output shouldContain "forged.yaml:1:"
        val lines = result.output.lines()
        lines.none { line -> line.startsWith("forged") } shouldBe true
    }
})
