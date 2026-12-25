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

import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.pipeline.isTrue
import com.davils.kapi.codegen.core.pipeline.place
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

internal class SchemaMarkers(private val scope: PlanScope) {
    fun isSensitive(schema: Schema): Boolean =
        applied(schema).any { source -> source.extensions.flag(Keywords.SENSITIVE).isTrue() }

    fun isReadOnly(schema: Schema): Boolean =
        applied(schema).any { source -> (source as? SchemaDefinition)?.isReadOnly == true }

    fun isWriteOnly(schema: Schema): Boolean =
        applied(schema).any { source -> (source as? SchemaDefinition)?.isWriteOnly == true }

    fun isIgnored(schema: Schema): Boolean =
        reached(schema, ::sameAs).any { source -> source.extensions.flag(Keywords.IGNORE).isTrue() }

    private fun applied(schema: Schema): Collection<Schema> =
        reached(schema) { source -> sameAs(source) + (source as? SchemaDefinition)?.allOf.orEmpty() }

    private fun reached(schema: Schema, next: (Schema) -> List<Schema>): Collection<Schema> {
        val found = linkedMapOf<Location, Schema>()
        val pending = ArrayDeque(listOf(schema))
        while (pending.isNotEmpty()) {
            val source = pending.removeFirst()
            val isNew = found.put(source.place, source) == null
            if (isNew) pending.addAll(next(source))
        }
        return found.values
    }

    private fun sameAs(schema: Schema): List<Schema> {
        val definition = schema as? SchemaDefinition ?: return emptyList()
        val target = definition.reference?.let(scope::targetOf)
        return listOfNotNull(target, SchemaKinds.optionalOf(definition), SchemaKinds.aliasOf(definition))
    }
}
