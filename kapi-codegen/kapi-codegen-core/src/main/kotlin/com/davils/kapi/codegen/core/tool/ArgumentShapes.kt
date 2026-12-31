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

import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.pipeline.place
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.schema.SchemaType

private const val BINARY: String = "binary"
private val nested: Set<SchemaType> = setOf(SchemaType.Object, SchemaType.Array)

internal class ArgumentShapes(private val scope: PlanScope) {
    fun isObject(schema: Schema?): Boolean = typesOf(schema) == setOf(SchemaType.Object)

    fun isFlat(schema: Schema): Boolean {
        val inner = applied(schema).flatMap(::innerOf)
        return inner.none(::isNested)
    }

    fun isJson(schema: Schema): Boolean {
        val types = typesOf(schema)
        val items = applied(schema).mapNotNull(SchemaDefinition::items)
        val isText = isText(schema)
        val isTexts = types == setOf(SchemaType.Array) && items.isNotEmpty() && items.all(::isText)
        return !isText && !isTexts
    }

    fun isBinary(schema: Schema): Boolean = applied(schema).any { part -> part.format == BINARY }

    fun propertiesOf(schema: Schema?): Map<String, Schema> {
        val declared = applied(schema).flatMap { part -> part.properties.entries }
        return declared.associate { [name, property] -> name to property }
    }

    private fun isText(schema: Schema): Boolean {
        val values = applied(schema).flatMap { part -> part.enumeration.orEmpty() }
        val isNamed = values.isNotEmpty() && values.all { value -> value is Value.Text }
        val types = typesOf(schema)
        val isScalar = types.isNotEmpty() && types.none { type -> type in nested }
        return isNamed || isScalar
    }

    private fun innerOf(part: SchemaDefinition): List<Schema> =
        part.properties.values + listOfNotNull(part.items, part.additionalProperties)

    private fun isNested(schema: Schema): Boolean = typesOf(schema).any { type -> type in nested }

    private fun typesOf(schema: Schema?): Set<SchemaType> {
        val parts = applied(schema)
        return parts.flatMapTo(mutableSetOf(), SchemaDefinition::types)
    }

    private fun applied(schema: Schema?): List<SchemaDefinition> {
        val found = linkedMapOf<Location, SchemaDefinition>()
        val pending = ArrayDeque(listOfNotNull(schema as? SchemaDefinition))
        while (pending.isNotEmpty()) {
            val part = pending.removeFirst()
            val isNew = found.put(part.place, part) == null
            if (isNew) pending += partsOf(part)
        }
        return found.values.toList()
    }

    private fun partsOf(schema: SchemaDefinition): List<SchemaDefinition> {
        val target = schema.reference?.let(scope::targetOf)
        return (listOfNotNull(target) + schema.allOf).filterIsInstance<SchemaDefinition>()
    }
}
