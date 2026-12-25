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

import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.schema.SchemaType
import java.util.IdentityHashMap

private const val DEEPEST: Int = 128

internal class NullRefusals(private val scope: PlanScope) {
    private val known: MutableMap<SchemaDefinition, Boolean> = IdentityHashMap()

    private var depth: Int = 0

    fun isRefused(schema: Schema): Boolean {
        val definition = schema as? SchemaDefinition ?: return false
        return known[definition] ?: decided(definition)
    }

    private fun decided(definition: SchemaDefinition): Boolean {
        if (depth >= DEEPEST) return false
        known[definition] = false
        depth += 1
        val isRefused = SchemaType.Null !in definition.types && refuses(definition)
        depth -= 1
        known[definition] = isRefused
        return isRefused
    }

    private fun refuses(definition: SchemaDefinition): Boolean {
        val values = definition.enumeration.orEmpty() + listOfNotNull(definition.constant)
        val isListed = values.isNotEmpty() && values.none { value -> value is Value.Null }
        return definition.types.isNotEmpty() || isListed || refusesByParts(definition)
    }

    private fun refusesByParts(definition: SchemaDefinition): Boolean {
        val target = definition.reference?.let(scope::targetOf)
        val choices = listOf(definition.oneOf, definition.anyOf).filter { choice -> choice.isNotEmpty() }
        return (listOfNotNull(target) + definition.allOf).any(::isRefused) ||
            choices.any { choice -> choice.all(::isRefused) }
    }
}
