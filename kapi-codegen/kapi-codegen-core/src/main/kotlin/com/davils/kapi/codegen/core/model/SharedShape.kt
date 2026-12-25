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

import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

internal class SharedShape(private val scope: PlanScope, private val composition: Composition) {
    fun audit(definition: SchemaDefinition, members: Map<String, ObjectShape>) {
        val own = composition.shapeOf(definition)
        val choice = SchemaKinds.choiceOf(definition)
        own.properties.forEach { [name, schema] ->
            val lacking = members.entries.firstOrNull { [_, member] ->
                !isDeclared(declared = member.properties[name], own = schema)
            }
            val what = "the property ${shown(name)} next to $choice"
            lacking?.let { [key, _] -> refuse(definition = definition, what = what, key = key) }
        }
        own.required.forEach { name ->
            val lacking = members.entries.firstOrNull { [_, member] -> name !in member.required }
            val what = "the required ${shown(name)} next to $choice"
            lacking?.let { [key, _] -> refuse(definition = definition, what = what, key = key) }
        }
        if (own.known != null) scope.unsupported(definition, "additionalProperties next to $choice")
        if (own.dependencies.isNotEmpty()) scope.unsupported(definition, "dependentRequired next to $choice")
    }

    private fun refuse(definition: SchemaDefinition, what: String, key: String) {
        scope.unsupported(definition, "$what, which the member ${shown(key)} does not declare the same way")
    }

    private fun isDeclared(declared: Schema?, own: Schema): Boolean {
        val type = (own as? SchemaDefinition)?.takeIf { schema -> SchemaKeywords.of(schema).isEmpty() }
        val isTyped = type != null && (declared as? SchemaDefinition)?.types == type.types
        val isOpen = declared != null && SchemaKeywords.acceptsAll(own)
        return isOpen || isTyped || declared == own
    }
}
