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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.pipeline.isTrue
import com.davils.kapi.codegen.core.pipeline.place
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

internal class SensitiveValues(private val scope: PlanScope) {
    fun isShown(schemas: List<Schema>): Boolean {
        val passed = mutableSetOf<Location>()
        val pending = ArrayDeque(schemas)
        var isFound = false
        while (pending.isNotEmpty() && !isFound) {
            val schema = pending.removeFirst()
            val isNew = passed.add(schema.place)
            val parts = partsOf(schema).filter { isNew }
            isFound = parts.any { part -> part.extensions.flag(Keywords.SENSITIVE).isTrue() }
            pending += parts.filterIsInstance<SchemaDefinition>().mapNotNull(::targetOf)
        }
        return isFound
    }

    private fun partsOf(schema: Schema): List<Schema> {
        val parts = schema.walk().filterIsInstance<Schema>()
        return parts.toList()
    }

    private fun targetOf(part: SchemaDefinition): Schema? = part.reference?.let(scope::targetOf)
}
