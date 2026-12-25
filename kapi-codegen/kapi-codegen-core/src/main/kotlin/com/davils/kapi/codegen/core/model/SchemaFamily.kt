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

package com.davils.kapi.codegen.core.model

import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

internal class SchemaFamily(private val scope: PlanScope) {
    private val schemas: Map<String, Schema> = scope.schemas.filterValues { schema -> !scope.isIgnored(schema) }

    private val children: Map<String, List<String>> = childrenOf(schemas)

    fun keyOf(definition: SchemaDefinition): String? =
        schemas.entries.firstNotNullOfOrNull { [key, schema] -> key.takeIf { schema === definition } }

    fun descendants(base: String): List<String> {
        val found = linkedSetOf(base)
        val pending = ArrayDeque(found)
        while (pending.isNotEmpty()) {
            val parent = pending.removeFirst()
            pending += children[parent].orEmpty().filter(found::add)
        }
        return (found - base).sorted()
    }

    private fun childrenOf(schemas: Map<String, Schema>): Map<String, List<String>> {
        val pairs = schemas.flatMap { [key, schema] -> parentsOf(schema).map { parent -> parent to key } }
        return pairs.groupBy(keySelector = { [parent, _] -> parent }, valueTransform = { [_, key] -> key })
    }

    private fun parentsOf(schema: Schema): Set<String> {
        val definition = schema as? SchemaDefinition
        val members = definition?.allOf.orEmpty().filterIsInstance<SchemaDefinition>()
        return members.mapNotNull { member -> member.reference?.let(scope::keyOf) }.toSet()
    }
}
