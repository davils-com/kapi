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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Generation
import com.davils.kapi.codegen.core.fixture.LIST_PETS
import com.davils.kapi.codegen.core.fixture.generator
import com.davils.kapi.codegen.core.fixture.get
import com.davils.kapi.codegen.core.options.Artifact
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.testing.MemoryResolver
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf

private const val LOCAL: String = "#/components/securitySchemes/key"

private const val SHARED: String = "shared.yaml#/token"

private const val UNKNOWN: String = "#/components/securitySchemes/none"

private const val ROUTES: String = "/PetstoreDefaultRoutes.kt"

private const val COMPONENTS: String = "components: {securitySchemes: {key: {type: apiKey, name: X-Key, in: header}}}"

private val shared: Map<DocumentUri, String> =
    mapOf(DocumentUri("file:/work/specs/shared.yaml") to "token: {type: http, scheme: bearer}\n")

private suspend fun readingOf(version: String, requirement: String): Reading {
    val head = listOf("openapi: $version", "info: {title: Petstore, version: 1.0.0}")
    val lines = head + get(LIST_PETS, "security: [$requirement]") + COMPONENTS
    val reader = OpenApi.reader { resolver = MemoryResolver(shared) }
    val text = lines.joinToString(separator = "\n", postfix = "\n")
    return reader.read(Source.Text(text, DocumentUri("file:/work/specs/petstore.yaml")))
}

private fun generationOf(document: Document): Generation {
    val generator = generator { artifacts = setOf(Artifact.Models, Artifact.Client, Artifact.Server) }
    return generator.generate(document, emptyList())
}

private suspend fun routesOf(requirement: String): String {
    val read = readingOf("3.2.0", requirement).shouldBeInstanceOf<Reading.Read>()
    val generated = generationOf(read.document).shouldBeInstanceOf<Generation.Generated>()
    return generated.files.first { file -> file.path.endsWith(ROUTES) }.content
}

class SecurityReferenceTest : FunSpec({
    context("a security scheme named by its URI") {
        test("is demanded under the name of the component it leads to") {
            routesOf("{'$LOCAL': []}") shouldContain """security = listOf(listOf(SchemeUse("key", """
        }

        test("is demanded under its URI when it is declared in another document") {
            routesOf("{'$SHARED': [read]}") shouldContain """security = listOf(listOf(SchemeUse("$SHARED", """
        }

        test("never opens an operation when it leads to nothing") {
            listOf("3.0.3", "3.1.0", "3.2.0").forEach { version ->
                listOf("{'$UNKNOWN': []}", "{key: [], '$UNKNOWN': []}", "{none: []}").forEach { requirement ->
                    val invalid = readingOf(version, requirement).shouldBeInstanceOf<Reading.Invalid>()
                    val refused = generationOf(invalid.partial).shouldBeInstanceOf<Generation.Refused>()

                    refused.diagnostics.map { it.code } shouldContain CodegenCodes.OPERATION_UNSUPPORTED
                }
            }
        }

        test("leaves an operation open only where the document says so") {
            routesOf("{}") shouldContain "security = listOf(listOf()),"
            routesOf("{'$LOCAL': []}") shouldNotContain "listOf(listOf())"
        }
    }
})
