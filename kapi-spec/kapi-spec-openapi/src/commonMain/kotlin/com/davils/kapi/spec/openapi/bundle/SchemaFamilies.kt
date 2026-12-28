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

package com.davils.kapi.spec.openapi.bundle

import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.read.reference.ReferenceKind
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal class SchemaFamilies(private val catalogue: ComponentCatalogue) {
    private val children: MutableMap<Target, MutableList<ComponentName>> = KeyedMap()

    init {
        val schemas = catalogue.declared.filter { name -> name.kind == ReferenceKind.Schema }
        schemas.forEach { schema ->
            parentsOf(schema).forEach { parent -> children.getOrPut(parent) { mutableListOf() }.add(schema) }
        }
    }

    fun descendantsOf(name: ComponentName): List<ComponentName> {
        if (definitionOf(name)?.discriminator == null) return emptyList()
        val passed = OrderedSet(listOf(name.key))
        val found = mutableListOf(name)
        var next = 0
        while (next < found.size) {
            val known = catalogue.targetsOf(found[next]).flatMap { target -> children[target].orEmpty() }
            found += known.filter { child -> passed.add(child.key) }
            next++
        }
        return found.drop(1)
    }

    private fun parentsOf(name: ComponentName): List<Target> {
        val parts = definitionOf(name)?.allOf.orEmpty()
        val references = parts.mapNotNull { part -> (part as? SchemaDefinition)?.reference }
        return references.map { reference -> reference.target }
    }

    private fun definitionOf(name: ComponentName): SchemaDefinition? {
        val content = catalogue.contentOf(name) as? Referable.Inline
        return content?.value as? SchemaDefinition
    }
}
