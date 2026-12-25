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

package com.davils.kapi.runtime.testing.contract.internal

import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.schema.FixedSchema
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

internal class SchemaParts(private val document: Document) {
    fun target(definition: SchemaDefinition): Schema? =
        definition.reference?.let { reference -> document.targets[reference.target] as? Schema }

    fun always(schema: Schema?): List<SchemaDefinition> = reached(schema) { definition -> definition.allOf }

    fun possible(schema: Schema?): List<SchemaDefinition> =
        reached(schema) { definition -> definition.allOf + definition.anyOf + definition.oneOf }

    fun names(schema: Schema?): Set<String> = possible(schema).flatMapTo(HashSet()) { part -> part.properties.keys }

    fun isOpen(schema: Schema?): Boolean {
        val additional = possible(schema).mapNotNull(SchemaDefinition::additionalProperties)
        return additional.any { found -> (found as? FixedSchema)?.isAccepting != false }
    }

    private fun reached(schema: Schema?, next: (SchemaDefinition) -> List<Schema>): List<SchemaDefinition> {
        val seen = HashSet<Target>()
        val pending = ArrayDeque(listOfNotNull(schema))
        val found = mutableListOf<SchemaDefinition>()
        while (pending.isNotEmpty()) {
            val definition = pending.removeFirst() as? SchemaDefinition ?: continue
            found += definition
            val isNew = definition.reference?.let { reference -> seen.add(reference.target) } == true
            pending += listOfNotNull(target(definition).takeIf { isNew }) + next(definition)
        }
        return found
    }
}
