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

package com.davils.kapi.codegen.core.asyncapi.schema

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.codegen.core.Codegen
import com.davils.kapi.codegen.core.GeneratedFile
import com.davils.kapi.codegen.core.GeneratedFileKind
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.asyncapi.GeneratorOptions
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.codegen.core.pipeline.place
import com.davils.kapi.spec.asyncapi.Document
import com.davils.kapi.spec.core.diagnostic.Diagnostic
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import com.squareup.kotlinpoet.CodeBlock

private const val COMPONENT_DEPTH: Int = 3

private const val QUOTE: String = "\""

private const val NEWLINE: String = "\n"

private const val SLASH: String = "/"

private const val PROVENANCE: String = "from = \""

private val componentPath: List<String> = listOf("components", "schemas")

internal class ModelRun(private val options: GeneratorOptions, private val report: Findings) {
    suspend fun run(document: Document, hoisted: List<Hoisted>): Models? {
        val root = document.place
        val uri = root.document
        val byKey = hoisted.associateBy(Hoisted::key)
        val text = JsonText.document(options.apiName, hoisted)
        val reading = OpenApi.reader().read(Source.Text(text, uri))
        reading.diagnostics.forEach { diagnostic -> remapped(diagnostic, byKey, root) }
        val read = reading as? Reading.Read
        val generator = generator()
        val generation = read?.let { found -> generator.generate(found.document) }
        generation?.run { diagnostics.forEach { diagnostic -> remapped(diagnostic, byKey, root) } }
        val generated = generation as? Generation.Generated
        return generated?.let { found ->
            Models(
                files = rewritten(found.files, uri, hoisted),
                catalog = found.catalog,
                uses = PayloadUses.of(generator.options, read.document),
            )
        }
    }

    private fun generator() = Codegen.openApi {
        packageName = options.packageName
        apiName = options.apiName
        typePrefix = options.typePrefix
        visibility = options.visibility
        generatorVersion = options.generatorVersion
        artifacts = setOf(Artifact.Models)
    }

    private fun remapped(diagnostic: Diagnostic, byKey: Map<String, Hoisted>, root: Location) {
        val tokens = diagnostic.location?.run { pointer.tokens }.orEmpty()
        val hoisted = byKey[tokens.getOrNull(2)]
        val location = hoisted?.let { found -> located(found, tokens.drop(COMPONENT_DEPTH)) } ?: root
        val moved = Diagnostic(
            code = diagnostic.code,
            severity = diagnostic.severity,
            message = diagnostic.message,
            location = location,
        )
        report.add(moved)
    }

    private fun located(hoisted: Hoisted, rest: List<String>): Location {
        val path = rest.runningFold<String, Value?>(hoisted.schema.definition) { value, token -> childOf(value, token) }
        val found = path.filterNotNull()
        return found.last().place
    }

    private fun childOf(value: Value?, token: String): Value? {
        val items = (value as? Value.Sequence)?.items
        val item = token.toIntOrNull()?.let { index -> items?.getOrNull(index) }
        return item ?: (value as? Value.Mapping)?.get(token)
    }

    private fun rewritten(files: List<GeneratedFile>, uri: DocumentUri, hoisted: List<Hoisted>): List<GeneratedFile> {
        val name = uri.value.substringAfterLast(SLASH)
        val moves = hoisted.mapNotNull { found -> moveOf(name, uri, found) }.toMap()
        val kotlin = files.filter { file -> file.kind == GeneratedFileKind.Kotlin }
        return kotlin.map { file ->
            val lines = file.content.split(NEWLINE).map { line -> provenanceOf(line, moves) }
            val content = lines.joinToString(NEWLINE)
            GeneratedFile(path = file.path, kind = file.kind, content = content, platform = file.platform)
        }
    }

    private fun provenanceOf(line: String, moves: Map<String, String>): String {
        val isProvenance = line.trimStart().startsWith(PROVENANCE)
        val named = line.substringAfter(PROVENANCE, missingDelimiterValue = "").substringBeforeLast(QUOTE)
        val tokens = named.split(SLASH).take(COMPONENT_DEPTH + 1)
        val from = QUOTE + tokens.joinToString(SLASH)
        val to = moves[from]?.takeIf { isProvenance } ?: return line
        return line.replaceFirst(oldValue = from, newValue = to)
    }

    private fun moveOf(name: String, uri: DocumentUri, hoisted: Hoisted): Pair<String, String>? {
        val synthetic = JsonPointer.of(componentPath + hoisted.key)
        val isMoved = hoisted.origin.document != uri || hoisted.origin.pointer != synthetic
        val document = hoisted.origin.document.value
        val origin = document.substringAfterLast(SLASH)
        val from = literal(name + "#" + synthetic.text)
        val to = literal(origin + "#" + hoisted.origin.pointer.text)
        return (from to to).takeIf { isMoved }
    }

    private fun literal(text: String): String {
        val code = CodeBlock.of("%S", text)
        return code.toString().removeSuffix(QUOTE)
    }
}
