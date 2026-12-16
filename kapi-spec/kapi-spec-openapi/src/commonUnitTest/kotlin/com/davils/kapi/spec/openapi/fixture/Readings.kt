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

package com.davils.kapi.spec.openapi.fixture

import com.davils.kapi.spec.core.diagnostic.Diagnostic
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.ReaderBuilder
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.testing.MemoryResolver
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.matchers.types.shouldBeInstanceOf

internal val petstoreUri: DocumentUri = DocumentUri("memory:/api/petstore.yaml")

internal val head31: List<String> = listOf("openapi: 3.1.0", "info:", "  title: Petstore", "  version: 1.0.0")

internal const val EMPTY_PATHS: String = "paths: {}"

internal val head30: List<String> = headOf("openapi: 3.0.3")

private val sections: List<String> = listOf("paths:", "components:", "webhooks:")

internal suspend fun reading(lines: List<String>, configure: ReaderBuilder.() -> Unit = {}): Reading {
    val reader = OpenApi.reader(configure)
    return reader.read(Source.Text(yamlOf(lines), petstoreUri))
}

internal suspend fun readingWith(
    documents: Map<DocumentUri, String>,
    lines: List<String>,
    configure: ReaderBuilder.() -> Unit = {},
): Reading = reading(lines) {
    resolver = MemoryResolver(documents)
    configure()
}

internal suspend fun readingOf(resource: String): Reading {
    val reader = OpenApi.reader()
    return reader.read(Source.Text(Resources.text(resource), petstoreUri))
}

internal suspend fun reading31(vararg lines: String): Reading = reading31(lines.asList())

internal suspend fun reading30(vararg lines: String): Reading = reading(head30 + lines)

internal suspend fun reading31(lines: List<String>): Reading = reading(completed(head31, lines))

internal fun Reading.errors(): List<ViolationCode> {
    val errors = diagnostics.filter(Diagnostic::isError)
    return errors.map(Diagnostic::code)
}

internal suspend fun reading30(lines: List<String>): Reading = reading(head30 + lines)

internal val head32: List<String> = listOf("openapi: 3.2.0") + head31.drop(1)

internal suspend fun reading32(vararg lines: String): Reading = reading32(lines.asList())

internal suspend fun reading32(lines: List<String>): Reading = reading(completed(head32, lines))

internal fun headOf(versionLine: String): List<String> = buildList {
    add(versionLine)
    addAll(head31.drop(1))
    add(EMPTY_PATHS)
}

private fun completed(head: List<String>, lines: List<String>): List<String> {
    val hasSection = lines.any { line -> sections.any(line::startsWith) }
    return buildList {
        addAll(head)
        addAll(lines)
        if (!hasSection) add(EMPTY_PATHS)
    }
}

internal fun Reading.readable(): Document {
    val read = (this as? Reading.Read)?.document
    val partial = (this as? Reading.Invalid)?.partial
    return checkNotNull(read ?: partial)
}

internal suspend fun Document.rewritten(): Document {
    val text = OpenApi.write(this)
    val reading = OpenApi.reader().read(Source.Text(text, petstoreUri))
    return reading.readable()
}

internal fun Reading.codes(): List<ViolationCode> = diagnostics.map(Diagnostic::code)

internal fun Reading.document(): Document {
    val read = shouldBeInstanceOf<Reading.Read>()
    return read.document
}

internal fun Reading.partial(): Document {
    val invalid = shouldBeInstanceOf<Reading.Invalid>()
    return invalid.partial
}
