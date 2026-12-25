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

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.emit.EnumEmitter
import com.davils.kapi.codegen.core.model.plan.EnumEntryPlan
import com.davils.kapi.codegen.core.model.plan.ModelPlan
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.naming.Identifiers
import com.davils.kapi.codegen.core.naming.NameClaim
import com.davils.kapi.codegen.core.naming.NameTable
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.spec.core.value.ExtensionReading
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

private const val INT32: String = "int32"

private const val NUMBER_PREFIX: String = "VALUE_"

private const val NEGATIVE: String = "MINUS_"

internal class EnumPlanner(private val scope: PlanScope) {
    fun plan(name: String, definition: SchemaDefinition): ModelPlan.EnumPlan {
        SchemaSupport.report(scope, definition, checked = setOf("enum"))
        val enumeration = definition.enumeration.orEmpty()
        val values = enumeration.filterNot { value -> value is Value.Null }
        val texts = values.filterIsInstance<Value.Text>().map { text -> text.value }
        val whole = values.filterIsInstance<Value.Number>()
        val numbers = whole.mapNotNull { number -> number.value.toLongOrNull() }
        val isNumbered = values.isNotEmpty() && numbers.size == values.size
        val isUniform = isNumbered || texts.size == values.size
        if (values.isEmpty() || !isUniform) refuse(definition)
        numbers.filter { number -> isNumbered && !isHeld(definition, number) }.forEach { number ->
            scope.unsupported(definition, "the value $number of an enumeration of the format $INT32")
        }
        val literals = numbers.map(Long::toString).takeIf { isNumbered } ?: texts
        return ModelPlan.EnumPlan(
            name = name,
            origin = scope.originOf(definition),
            base = baseOf(definition, isNumbered),
            entries = entries(definition, literals, isNumbered),
            description = SchemaKinds.describe(definition),
        )
    }

    private fun refuse(definition: SchemaDefinition) {
        scope.findings.error(
            CodegenCodes.ENUM_VALUES,
            "An enumeration needs at least one value, and its values are either all texts or all whole numbers",
            definition.location,
        )
    }

    private fun isHeld(definition: SchemaDefinition, number: Long): Boolean =
        definition.format != INT32 || number in Int.MIN_VALUE..Int.MAX_VALUE

    private fun baseOf(definition: SchemaDefinition, isNumbered: Boolean): ScalarKind {
        if (!isNumbered) return ScalarKind.Text
        return ScalarKind.Int.takeIf { definition.format == INT32 } ?: ScalarKind.Long
    }

    private fun entries(
        definition: SchemaDefinition,
        literals: List<String>,
        isNumbered: Boolean,
    ): List<EnumEntryPlan> {
        val declared = declaredNames(definition).takeIf { names -> names.size == literals.size }
        val names = declared ?: literals.map { literal -> derived(literal, isNumbered) }
        val table = NameTable(scope.findings)
        val entries = literals.zip(names) { literal, name -> EnumEntryPlan(name, literal) }
        entries.forEach { [name, literal] ->
            val origin = "The entry ${shown(literal)}"
            table.claim(NameClaim(name = name, origin = origin, location = definition.location))
            if (name == EnumEmitter.ENTRIES) collide(definition, origin)
        }
        return entries
    }

    private fun collide(definition: SchemaDefinition, origin: String) {
        scope.findings.error(
            CodegenCodes.NAME_COLLISION,
            "$origin becomes ${EnumEmitter.ENTRIES}, which the generated class uses itself; name it with " +
                "${Keywords.ENUM_NAMES}",
            definition.location,
        )
    }

    private fun declaredNames(definition: SchemaDefinition): List<String> {
        val readings = listOf(
            definition.extensions.texts(Keywords.ENUM_NAMES),
            definition.extensions.texts(Keywords.ENUM_NAMES_ALIAS),
        )
        val present = readings.filterIsInstance<ExtensionReading.Present<List<String>>>()
        return present.firstOrNull()?.value.orEmpty()
    }

    private fun derived(literal: String, isNumbered: Boolean): String {
        if (!isNumbered) return Identifiers.constant(literal)
        return NUMBER_PREFIX + literal.replace(oldValue = "-", newValue = NEGATIVE)
    }
}
