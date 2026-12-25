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

import com.davils.kapi.codegen.core.ModelKind
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.schema.SchemaType

private val onlyNull: Set<SchemaType> = setOf(SchemaType.Null)

private val objectOnly: Set<SchemaType> = setOf(SchemaType.Object)

private val referring: Set<String> = setOf($$"$ref", "allOf", "anyOf", "oneOf")

private val wrapping: Set<String> = setOf("allOf")

private val narrowing: Set<String> = setOf("required", "additionalProperties", "dependentRequired")

internal object SchemaKinds {
    fun kindOf(schema: Schema): ModelKind? {
        val definition = schema as? SchemaDefinition
        return definition?.let(::kindOf)
    }

    fun isNull(schema: Schema): Boolean {
        val definition = schema as? SchemaDefinition
        return definition?.types == onlyNull && SchemaKeywords.of(definition).none(referring::contains)
    }

    fun isNarrowed(definition: SchemaDefinition): Boolean =
        definition.reference != null && SchemaKeywords.of(definition).any(narrowing::contains)

    fun isNullable(definition: SchemaDefinition): Boolean {
        val hasNull = definition.enumeration.orEmpty().any { value -> value is Value.Null }
        return hasNull || SchemaType.Null in definition.types
    }

    fun isComposable(definition: SchemaDefinition): Boolean =
        definition.properties.isNotEmpty() || definition.allOf.isNotEmpty() || isNarrowed(definition)

    fun isObject(definition: SchemaDefinition): Boolean {
        val keywords = SchemaKeywords.of(definition) - SchemaKeywords.limits - SchemaKeywords.conditions
        val structure = keywords - SchemaKeywords.refused
        val isStructured = keywords.isNotEmpty() && SchemaKeywords.objects.containsAll(structure)
        return isStructured && objectOnly.containsAll(definition.types - SchemaType.Null)
    }

    fun isUnconstrained(schema: Schema): Boolean {
        val definition = schema as? SchemaDefinition ?: return false
        val keywords = SchemaKeywords.of(definition) - SchemaKeywords.conditions
        return keywords.isEmpty() && objectOnly.containsAll(definition.types)
    }

    fun isLimit(schema: Schema): Boolean {
        val definition = schema as? SchemaDefinition ?: return false
        val keywords = SchemaKeywords.of(definition) - SchemaKeywords.conditions
        val isLimiting = keywords.isNotEmpty() && SchemaKeywords.limits.containsAll(keywords)
        return isLimiting && definition.types.isEmpty()
    }

    fun aliasOf(definition: SchemaDefinition): Schema? {
        val bases = definition.allOf.filterNot { member -> isUnconstrained(member) || isLimit(member) }
        val beside = SchemaKeywords.of(definition) - SchemaKeywords.limits - SchemaKeywords.conditions
        val isWrapper = beside == wrapping && onlyNull.containsAll(definition.types)
        return bases.singleOrNull().takeIf { isWrapper }
    }

    fun describe(definition: SchemaDefinition): String? {
        val texts = listOfNotNull(definition.title, definition.description)
        return texts.joinToString(separator = "\n\n").ifEmpty { null }
    }

    fun alternativesOf(definition: SchemaDefinition): List<Schema> = definition.oneOf.ifEmpty { definition.anyOf }

    fun choiceOf(definition: SchemaDefinition): String = "oneOf".takeIf { definition.oneOf.isNotEmpty() } ?: "anyOf"

    fun optionalOf(definition: SchemaDefinition): Schema? {
        val alternatives = alternativesOf(definition)
        val others = alternatives.filterNot(::isNull)
        return others.singleOrNull().takeIf { alternatives.size == 2 }
    }

    private fun kindOf(definition: SchemaDefinition): ModelKind? {
        val isChoice = alternativesOf(definition).isNotEmpty() && optionalOf(definition) == null
        val isUnion = isChoice || definition.discriminator != null
        val composed = ModelKind.Object.takeIf { isComposable(definition) }
        val structured = ModelKind.Union.takeIf { isUnion } ?: composed
        return ModelKind.Enum.takeIf { definition.enumeration != null } ?: structured
    }
}
