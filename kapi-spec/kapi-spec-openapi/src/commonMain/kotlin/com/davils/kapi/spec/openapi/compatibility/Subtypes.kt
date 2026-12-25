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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.core.collection.associateKeyed
import com.davils.kapi.spec.core.compatibility.ChangeLog
import com.davils.kapi.spec.core.compatibility.SchemaView
import com.davils.kapi.spec.core.compatibility.SubtypeIndex
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kore.core.annotation.DavilsInternal

private const val SCHEMA_POINTER: String = "#/components/schemas/"

internal class Subtypes(private val side: Side, log: ChangeLog) {
    private val components: Map<String, Schema> by lazy {
        val shared = side.document.components
        shared?.schemas.orEmpty()
    }

    private val index: SubtypeIndex by lazy {
        SubtypeIndex(components = components.entries.associateKeyed(::viewed), log = log)
    }

    fun of(view: SchemaView, definition: SchemaDefinition): Map<String, SchemaView> {
        val mapping = definition.discriminator?.mapping ?: return emptyMap()
        val mapped = mapping.entries.mapNotNull { [value, text] ->
            schemaOf(definition, text)?.let { schema -> value to side.viewOf(schema) }
        }
        return index.of(view = view, mapped = mapped.associateKeyed { pair -> pair })
    }

    fun unknown(definition: SchemaDefinition): Map<String, String> {
        val mapping = definition.discriminator?.mapping.orEmpty()
        return mapping.filterValues { text -> schemaOf(definition, text) == null }
    }

    private fun viewed(entry: Map.Entry<String, Schema>): Pair<String, SchemaView> =
        entry.key to side.viewOf(entry.value)

    private fun schemaOf(definition: SchemaDefinition, text: String): Schema? {
        val base = definition.location?.document
        val reference = UriResolution.parse(text)
        val component = components[text.removePrefix(SCHEMA_POINTER)]
        if (component != null || base == null || reference == null) return component
        return UriResolution.target(base, reference)?.let(side.document.targets::get) as? Schema
    }
}
