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

import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kore.core.annotation.DavilsInternal

internal class HiddenProperties(private val document: Document) {
    fun of(schema: SchemaDefinition, use: SchemaUse): Set<String> {
        val declared = composed(schema).flatMap { part -> part.properties.entries }
        val hidden = declared.filter { [_, property] -> isHidden(property, use) }
        return hidden.map { [name, _] -> name }.toSet()
    }

    private fun isHidden(property: Schema, use: SchemaUse): Boolean {
        val definition = property as? SchemaDefinition ?: return false
        return composed(definition).any { part ->
            when (use) {
                SchemaUse.Input, SchemaUse.Patch -> part.isReadOnly
                SchemaUse.Output -> part.isWriteOnly
            }
        }
    }

    private fun composed(schema: SchemaDefinition): List<SchemaDefinition> {
        val passed = mutableSetOf<Target>()
        val found = mutableListOf(schema)
        var next = 0
        while (next < found.size) {
            val part = found[next]
            val target = part.reference?.target
            if (target != null && passed.add(target)) found += definitionsAt(target)
            found += part.allOf.filterIsInstance<SchemaDefinition>()
            next++
        }
        return found
    }

    private fun definitionsAt(target: Target): List<SchemaDefinition> =
        listOf(document.targets[target]).filterIsInstance<SchemaDefinition>()
}
