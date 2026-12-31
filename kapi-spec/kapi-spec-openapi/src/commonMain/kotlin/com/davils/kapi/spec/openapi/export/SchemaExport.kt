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

import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Writes the schemas of a document as JSON Schema 2020-12 that stands alone, such as for the tools of a model.
 *
 * Internal to kapi: the generator embeds the schemas into the tools it generates.
 *
 * - What a reference leads to becomes a definition, named after its component or, outside the components, after the
 *   last part of its address. The definitions of what is sent and of what is answered are kept apart, because
 *   `readOnly` and `writeOnly` give one component two shapes.
 * - The keywords of OpenAPI 3.0 are translated, such as `nullable` and an exclusive bound that is a flag.
 * - A discriminator becomes the constant of its property in each alternative. A reference to a schema with a
 *   discriminator that others extend through `allOf` allows each of those.
 * - Left out are `xml`, `externalDocs`, `discriminator`, `$id`, `$anchor`, `$comment`, `$schema`, extensions and
 *   unknown keywords.
 *
 * The same document and calls yield the same JSON on every platform. An export is not safe to share between threads.
 *
 * @param document the document, read without an error.
 * @since 2.3.0
 */
@DavilsInternal
public class SchemaExport(document: Document) {
    private val names: ExportNames = ExportNames(document)
    private val writer: ExportWriter = ExportWriter(document, names)
    private val sent: MutableMap<String, Exported> = KeyedMap()
    private val answered: MutableMap<String, Exported> = KeyedMap()

    /**
     * Writes [schema] and every definition it leads to.
     *
     * @param schema a schema of the document.
     * @param use what a value of the schema is used for.
     * @return the schema and the names of its definitions.
     * @since 2.3.0
     */
    public fun write(schema: Schema, use: SchemaUse): ExportedSchema {
        val written = names.exported { writer.write(Place(schema, use)) }
        var next = names.next()
        while (next != null) {
            val definition = next
            of(definition.use)[definition.key] = names.exported { writer.write(definition) }
            next = names.next()
        }
        val shared = of(use)
        val reached = reached(shared, written.uses)
        val refusals = written.refusals + reached.flatMap { name -> shared.getValue(name).refusals }
        return ExportedSchema(content = written.content, definitions = reached, refusals = refusals.distinct())
    }

    /**
     * Returns the definitions written so far.
     *
     * @param use what they are used for; [SchemaUse.Input] and [SchemaUse.Patch] share theirs.
     * @return the definitions by their names, sorted.
     * @since 2.3.0
     */
    public fun definitions(use: SchemaUse): JsonObject {
        val sorted = of(use).entries.sortedBy { [name, _] -> name }
        val written = KeyedMap<String, JsonElement>()
        sorted.forEach { [name, exported] -> written[name] = exported.content }
        return JsonObject(written)
    }

    private fun of(use: SchemaUse): MutableMap<String, Exported> = when (use) {
        SchemaUse.Input, SchemaUse.Patch -> sent
        SchemaUse.Output -> answered
    }

    private fun reached(all: Map<String, Exported>, direct: List<String>): List<String> {
        val found = direct.toMutableSet()
        val pending = ArrayDeque(direct)
        while (pending.isNotEmpty()) {
            pending += all.getValue(pending.removeFirst()).uses.filter(found::add)
        }
        return found.sorted()
    }
}
