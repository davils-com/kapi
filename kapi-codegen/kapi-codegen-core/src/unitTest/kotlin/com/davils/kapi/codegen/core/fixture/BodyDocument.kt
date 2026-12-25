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
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.source.Source
import com.davils.kapi.spec.openapi.OpenApi
import com.davils.kapi.spec.openapi.Reading
import com.davils.kapi.spec.schema.Compilation
import com.davils.kapi.spec.schema.CompiledSchema
import com.davils.kapi.spec.schema.JsonSchema
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val JSON: String = "application/json"

private val uri: DocumentUri = DocumentUri("file:/work/specs/petstore.json")

private fun objectOf(vararg entries: Pair<String, JsonElement>): JsonObject = JsonObject(entries.toMap())

private fun textOf(value: String): JsonPrimitive = JsonPrimitive(value)

internal class BodyDocument(
    schemas: Map<String, String>,
    private val mediaType: String = JSON,
    private val version: String = "3.1.0",
) {
    private val parsed: Map<String, JsonElement> = schemas.mapValues { [_, schema] -> Json.parseToJsonElement(schema) }

    private val components: JsonObject = objectOf("schemas" to JsonObject(parsed))

    private val text: String
        get() {
            val named = parsed.map { [name, _] -> path("named$name", referenceTo(name)) }
            val inline = parsed.map { [name, schema] -> path("inline$name", schema) }
            val paths = named + inline
            val document = objectOf(
                "openapi" to textOf(version),
                "info" to objectOf("title" to textOf("Petstore"), "version" to textOf("1")),
                "paths" to JsonObject(paths.toMap()),
                "components" to components,
            )
            return document.toString()
        }

    suspend fun generation(): Generation {
        val reading = read(Source.Text(text, uri))
        val generator = generator { artifacts = setOf(Artifact.Models, Artifact.Server) }
        return generator.generate(reading.document, reading.sources)
    }

    suspend fun schemaOf(name: String): CompiledSchema {
        val root = JsonObject(referenceTo(name) + ("components" to components))
        val compilation = JsonSchema.compiler().compile(root)
        return compilation.shouldBeInstanceOf<Compilation.Compiled>().schema
    }

    private suspend fun read(source: Source): Reading.Read {
        val reading = OpenApi.reader().read(source)
        return reading.shouldBeInstanceOf<Reading.Read>()
    }

    private fun referenceTo(name: String): JsonObject = objectOf($$"$ref" to textOf("#/components/schemas/$name"))

    private fun path(name: String, schema: JsonElement): Pair<String, JsonElement> {
        val body = objectOf(
            "required" to JsonPrimitive(true),
            "content" to objectOf(mediaType to objectOf("schema" to schema)),
        )
        val operation = objectOf(
            "operationId" to textOf(name),
            "requestBody" to body,
            "responses" to objectOf("204" to objectOf("description" to textOf("done"))),
        )
        return "/$name" to objectOf("post" to operation)
    }
}
