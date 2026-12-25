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
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.schema.SchemaType

private val numeric: Set<SchemaType> = setOf(SchemaType.Integer, SchemaType.Number)

internal class Shapes(private val parts: SchemaParts) {
    fun types(schema: Schema?): Set<SchemaType> = Search(::declared).of(schema)

    fun itemTypes(schema: Schema?): Set<SchemaType> = Search { definition -> types(definition.items) }.of(schema)

    fun propertyTypes(schema: Schema?, name: String): Set<SchemaType> = Search { definition ->
        types(definition.properties[name] ?: definition.additionalProperties)
    }.of(schema)

    fun propertyItemTypes(schema: Schema?, name: String): Set<SchemaType> = Search { definition ->
        itemTypes(definition.properties[name] ?: definition.additionalProperties)
    }.of(schema)

    private fun declared(definition: SchemaDefinition): Set<SchemaType> {
        val values = definition.enumeration ?: listOfNotNull(definition.constant)
        val named = definition.types.ifEmpty { values.flatMapTo(HashSet(), ::typesOf) }
        val widened = named + numeric.takeIf { SchemaType.Number in named }.orEmpty()
        val implied = setOf(SchemaType.Object).takeIf { definition.properties.isNotEmpty() }
        return widened.ifEmpty { implied.orEmpty() }
    }

    private fun typesOf(value: Value): Set<SchemaType> = when (value) {
        is Value.Null -> setOf(SchemaType.Null)
        is Value.Flag -> setOf(SchemaType.Boolean)
        is Value.Number -> numeric
        is Value.Text -> setOf(SchemaType.String)
        is Value.Sequence -> setOf(SchemaType.Array)
        is Value.Mapping -> setOf(SchemaType.Object)
    }

    private inner class Search(private val own: (SchemaDefinition) -> Set<SchemaType>) {
        private val seen: MutableSet<Target> = HashSet()

        private val searching = DeepRecursiveFunction<Schema, Set<SchemaType>> { schema -> found(schema) }

        fun of(schema: Schema?): Set<SchemaType> = schema?.let(searching::invoke).orEmpty()

        private suspend fun DeepRecursiveScope<Schema, Set<SchemaType>>.found(schema: Schema): Set<SchemaType> {
            val definition = schema as? SchemaDefinition ?: return emptySet()
            val isNew = definition.reference?.let { reference -> seen.add(reference.target) } == true
            val target = parts.target(definition).takeIf { isNew }
            val required = listOfNotNull(target) + definition.allOf
            val constraints = listOf(own(definition)) + required.map { part -> callRecursive(part) }
            val choices = listOf(definition.anyOf, definition.oneOf).map { branches ->
                branches.flatMap { branch -> callRecursive(branch) }.toSet()
            }
            val known = (constraints + choices).filter(Set<SchemaType>::isNotEmpty)
            return known.reduceOrNull(::narrowed).orEmpty()
        }

        private fun narrowed(left: Set<SchemaType>, right: Set<SchemaType>): Set<SchemaType> =
            left.intersect(right).ifEmpty { left + right }
    }
}
