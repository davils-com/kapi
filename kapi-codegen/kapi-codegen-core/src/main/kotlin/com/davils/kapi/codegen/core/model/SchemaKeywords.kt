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

import com.davils.kapi.spec.openapi.model.schema.FixedSchema
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition

private val limitsOf: Map<String, (SchemaDefinition) -> Boolean> = linkedMapOf(
    "minimum" to { schema -> schema.minimum?.isExclusive == false },
    "exclusiveMinimum" to { schema -> schema.minimum?.isExclusive == true },
    "maximum" to { schema -> schema.maximum?.isExclusive == false },
    "exclusiveMaximum" to { schema -> schema.maximum?.isExclusive == true },
    "multipleOf" to { schema -> schema.multipleOf != null },
    "minLength" to { schema -> schema.minLength != null },
    "maxLength" to { schema -> schema.maxLength != null },
    "pattern" to { schema -> schema.pattern != null },
    "minItems" to { schema -> schema.minItems != null },
    "maxItems" to { schema -> schema.maxItems != null },
    "uniqueItems" to { schema -> schema.hasUniqueItems },
    "minProperties" to { schema -> schema.minProperties != null },
    "maxProperties" to { schema -> schema.maxProperties != null },
    "const" to { schema -> schema.constant != null },
)

private val objectsOf: Map<String, (SchemaDefinition) -> Boolean> = linkedMapOf(
    "properties" to { schema -> schema.properties.isNotEmpty() },
    "required" to { schema -> schema.required.isNotEmpty() },
    "additionalProperties" to { schema -> !SchemaKeywords.acceptsAll(schema.additionalProperties) },
    "dependentRequired" to { schema -> schema.dependentRequired.isNotEmpty() },
)

private val shapesOf: Map<String, (SchemaDefinition) -> Boolean> = linkedMapOf(
    $$"$ref" to { schema -> schema.reference != null },
    $$"$dynamicRef" to { schema -> schema.dynamicReference != null },
    "enum" to { schema -> schema.enumeration != null },
    "items" to { schema -> !SchemaKeywords.acceptsAll(schema.items) },
    "prefixItems" to { schema -> schema.prefixItems.isNotEmpty() },
    "patternProperties" to { schema -> schema.patternProperties.isNotEmpty() },
    "allOf" to { schema -> schema.allOf.isNotEmpty() },
    "anyOf" to { schema -> schema.anyOf.isNotEmpty() },
    "oneOf" to { schema -> schema.oneOf.isNotEmpty() },
)

private val conditionsOf: Map<String, (SchemaDefinition) -> Boolean> = linkedMapOf(
    "not" to { schema -> schema.not != null },
    "if" to { schema -> schema.condition != null },
    "then" to { schema -> schema.consequence != null },
    "else" to { schema -> schema.alternative != null },
    "contains" to { schema -> schema.contains != null },
    "minContains" to { schema -> schema.minContains != null },
    "maxContains" to { schema -> schema.maxContains != null },
    "propertyNames" to { schema -> schema.propertyNames != null },
    "dependentSchemas" to { schema -> schema.dependentSchemas.isNotEmpty() },
    "unevaluatedItems" to { schema -> schema.unevaluatedItems != null },
    "unevaluatedProperties" to { schema -> schema.unevaluatedProperties != null },
)

internal object SchemaKeywords {
    private val all: Map<String, (SchemaDefinition) -> Boolean> = shapesOf + objectsOf + limitsOf + conditionsOf

    val shapes: Set<String> = shapesOf.keys + objectsOf.keys

    val limits: Set<String> = limitsOf.keys

    val conditions: Set<String> = conditionsOf.keys

    val refused: Set<String> = setOf("prefixItems", "patternProperties", $$"$dynamicRef")

    val choices: Set<String> = setOf("oneOf", "anyOf")

    val objects: Set<String> = objectsOf.keys + $$"$ref" + "allOf"

    fun of(definition: SchemaDefinition): Set<String> = all.filterValues { isPresent -> isPresent(definition) }.keys

    fun acceptsAll(schema: Schema?): Boolean {
        val isFixed = (schema as? FixedSchema)?.isAccepting == true
        val definition = schema as? SchemaDefinition
        val isEmpty = definition != null && definition.types.isEmpty() && of(definition).isEmpty()
        return schema == null || isFixed || isEmpty
    }
}
