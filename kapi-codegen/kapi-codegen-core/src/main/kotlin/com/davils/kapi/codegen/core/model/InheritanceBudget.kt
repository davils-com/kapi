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

private const val BASE: Long = 20_000L

private const val FACTOR: Long = 4L

private const val CHARACTERS: Int = 128

internal class InheritanceBudget {
    private var allowed: Long = BASE

    private var spent: Long = 0L

    var isExhausted: Boolean = false
        private set

    fun grant(own: ObjectShape) {
        allowed += weightOf(own) * FACTOR
    }

    fun spend(inherited: ObjectShape) {
        spent += weightOf(inherited)
        isExhausted = isExhausted || spent > allowed
    }

    private fun weightOf(shape: ObjectShape): Long {
        val dependents = shape.dependencies.values.sumOf { names -> names.size }
        return shape.properties.values.sumOf(::weightOf) + shape.required.size + dependents
    }

    private fun weightOf(schema: Schema): Long {
        val definition = schema as? SchemaDefinition
        val texts = listOfNotNull(definition?.description, definition?.pattern)
        return 1L + texts.sumOf(String::length) / CHARACTERS
    }
}
