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

package com.davils.kapi.codegen.core.fixture

import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.codegen.core.options.GeneratorBuilder
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.matchers.types.shouldBeInstanceOf

internal const val MARKED: String = "x-kapi-mcp: true"

internal suspend fun toolGenerationOf(lines: List<String>, configure: GeneratorBuilder.() -> Unit = {}): Generation {
    val written = textOf(lines)
    val text = written.replace(oldValue = "openapi: 3.1.0", newValue = "openapi: 3.2.0")
    val source = Source.Text(text, DocumentUri("file:/work/specs/petstore.yaml"))
    val reading = OpenApi.reader().read(source)
    val read = reading.shouldBeInstanceOf<Reading.Read>()
    val generator = generator {
        artifacts = setOf(Artifact.Tools)
        configure()
    }
    return generator.generate(read.document, read.sources)
}

internal suspend fun toolsOf(lines: List<String>, configure: GeneratorBuilder.() -> Unit = {}): String {
    val generated = toolGenerationOf(lines, configure).shouldBeInstanceOf<Generation.Generated>()
    return generated.files.single { file -> file.path.endsWith("/tool/PetstoreTools.kt") }.content
}

internal fun Generation.messages(): List<String> = diagnostics.map(Diagnostic::message)

internal suspend fun toolRefusalsOf(lines: List<String>): List<String> {
    val generation = toolGenerationOf(lines).shouldBeInstanceOf<Generation.Refused>()
    return generation.messages().map { message -> message.removePrefix("The operation readPet cannot be a tool: ") }
}

internal suspend fun toolCodesOf(lines: List<String>): List<ViolationCode> = toolGenerationOf(lines).codes()

internal fun offered(vararg fields: String, method: String = "get", path: String = "/pets"): List<String> {
    val named = listOf("operationId: readPet", "description: Reads a pet")
    return paths("'$path': {$method: {${(named + fields).joinToString()}}}")
}

internal fun answering(content: String): String = "responses: {'200': {description: ok, content: {$content}}}"
