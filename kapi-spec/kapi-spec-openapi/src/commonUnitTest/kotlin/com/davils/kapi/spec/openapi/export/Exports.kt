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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.openapi.export

import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.fixture.document31
import com.davils.kapi.spec.openapi.fixture.parts
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.schema.Compilation
import com.davils.kapi.spec.schema.CompiledSchema
import com.davils.kapi.spec.schema.JsonSchema
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal fun json(text: String): JsonElement = Json.parseToJsonElement(text)

private fun Document.schemaNamed(name: String): Schema {
    val schemas = parts().schemas
    return schemas.getValue(name)
}

internal class Exports(private val document: Document, private val use: SchemaUse) {
    val export: SchemaExport = SchemaExport(document)

    fun of(name: String, use: SchemaUse = this.use): ExportedSchema = export.write(document.schemaNamed(name), use)

    fun written(name: String): JsonElement {
        val exported = of(name)
        exported.refusals.shouldBeEmpty()
        return exported.content
    }

    fun definition(name: String): JsonElement = export.definitions(use).getValue(name)

    suspend fun compiled(name: String): CompiledSchema {
        val exported = of(name)
        val shared = export.definitions(use).filterKeys { key -> key in exported.definitions }
        val root = JsonObject(mapOf("allOf" to JsonArray(listOf(exported.content)), $$"$defs" to JsonObject(shared)))
        val compilation = JsonSchema.compiler().compile(root)
        return compilation.shouldBeInstanceOf<Compilation.Compiled>().schema
    }

    companion object {
        suspend fun of(schemas: String, use: SchemaUse = SchemaUse.Input): Exports {
            val document = document31(textOf(schemas))
            return Exports(document, use)
        }

        fun textOf(schemas: String): String {
            val text = schemas.trimIndent().prependIndent("    ")
            val lines = listOf("paths: {}", "components:", "  schemas:", text)
            return lines.joinToString("\n")
        }
    }
}
