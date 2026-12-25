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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.MediaTypes
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.model.SchemaFormats
import com.davils.kapi.codegen.core.model.SchemaKeywords
import com.davils.kapi.codegen.core.model.SchemaPatterns
import com.davils.kapi.codegen.core.model.SchemaRules
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.spec.openapi.model.content.MediaType
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.schema.SchemaType

private const val TEXT: String = "text/"

private val lengths: Set<String> = setOf("minLength", "maxLength")

private val readable: Set<SchemaType> = setOf(SchemaType.String)

internal class BinaryPlanner(private val scope: PlanScope) {
    private val patterns: SchemaPatterns = SchemaPatterns(scope)

    fun contentOf(type: String, media: MediaType): TypeUse? {
        val definition = resolvedOf(media.schema) ?: return null
        val isText = MediaTypes.essenceOf(type).startsWith(TEXT)
        val content = text(definition).takeIf { isText } ?: bytes(definition)
        report(definition, isText)
        formatted(definition)
        return content.takeIf { use -> use.rules.isNotEmpty() }
    }

    fun unchecked(media: MediaType) {
        val definition = resolvedOf(media.schema) ?: return
        unchecked(definition, checked = emptySet())
    }

    private fun text(definition: SchemaDefinition): TypeUse {
        val rules = SchemaRules.text(definition)
        patterns.audit(definition, rules)
        return TypeUse(TypeShape.Scalar(ScalarKind.Text), rules = rules)
    }

    private fun bytes(definition: SchemaDefinition): TypeUse =
        TypeUse(TypeShape.Scalar(ScalarKind.Bytes), rules = SchemaRules.bytes(definition))

    private fun report(definition: SchemaDefinition, isText: Boolean) {
        unchecked(definition, checked = lengths + setOf(PATTERN).filter { isText })
        val isTyped = definition.types.isEmpty() || definition.types.any(readable::contains)
        if (!isTyped) scope.unchecked(definition, "type")
    }

    private fun formatted(definition: SchemaDefinition) {
        val format = SchemaFormats.unchecked(definition.format, ScalarKind.Bytes)
        format?.let { what -> scope.unchecked(definition, what) }
    }

    private fun resolvedOf(schema: Schema?): SchemaDefinition? {
        val chain = generateSequence(schema as? SchemaDefinition, ::referenced).take(MOST_REFERENCES)
        val definitions = chain.toList()
        definitions.dropLast(1).forEach { definition -> unchecked(definition, checked = setOf(REFERENCE)) }
        return definitions.lastOrNull()
    }

    private fun referenced(definition: SchemaDefinition): SchemaDefinition? {
        val target = definition.reference?.let(scope::componentOf)
        return target as? SchemaDefinition
    }

    private fun unchecked(definition: SchemaDefinition, checked: Set<String>) {
        val rest = SchemaKeywords.of(definition) - checked
        rest.forEach { keyword -> scope.unchecked(definition, keyword) }
    }

    private companion object {
        const val MOST_REFERENCES: Int = 16

        const val PATTERN: String = "pattern"

        const val REFERENCE: String = $$"$ref"
    }
}
