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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.core.compatibility

import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.value.NumberValue
import com.davils.kapi.spec.core.value.Value
import com.davils.kore.core.annotation.DavilsInternal

private const val NULL: String = "null"

private val numeric: Set<String> = setOf("integer", "number")

internal class TypedView(private val origin: SchemaView, private val type: String) : SchemaView() {
    private val isText: Boolean = type == "string"

    private val isNumber: Boolean = type in numeric

    private val isArray: Boolean = type == "array"

    private val isObject: Boolean = type == "object"

    override val location: Location? get() = origin.location

    override val target: SchemaView? get() = null

    override val isUnresolved: Boolean get() = false

    override val isAccepting: Boolean? get() = null

    override val opaque: Value? get() = null

    override val types: Set<String> get() = setOf(type)

    override val format: String? get() = origin.format.takeIf { isText || isNumber }

    override val pattern: String? get() = origin.pattern.takeIf { isText }

    override val enumeration: List<Value>? get() = origin.enumeration?.takeUnless(::isOnlyNull)

    override val constant: Value? get() = origin.constant

    override val minLength: NumberValue? get() = origin.minLength.takeIf { isText }

    override val maxLength: NumberValue? get() = origin.maxLength.takeIf { isText }

    override val minimum: NumberValue? get() = origin.minimum.takeIf { isNumber }

    override val isMinimumExclusive: Boolean get() = isNumber && origin.isMinimumExclusive

    override val maximum: NumberValue? get() = origin.maximum.takeIf { isNumber }

    override val isMaximumExclusive: Boolean get() = isNumber && origin.isMaximumExclusive

    override val multipleOf: NumberValue? get() = origin.multipleOf.takeIf { isNumber }

    override val minItems: NumberValue? get() = origin.minItems.takeIf { isArray }

    override val maxItems: NumberValue? get() = origin.maxItems.takeIf { isArray }

    override val hasUniqueItems: Boolean get() = isArray && origin.hasUniqueItems

    override val minProperties: NumberValue? get() = origin.minProperties.takeIf { isObject }

    override val maxProperties: NumberValue? get() = origin.maxProperties.takeIf { isObject }

    override val properties: Map<String, SchemaView> get() = origin.properties.takeIf { isObject }.orEmpty()

    override val required: List<String> get() = origin.required.takeIf { isObject }.orEmpty()

    override val additionalProperties: SchemaView? get() = origin.additionalProperties.takeIf { isObject }

    override val items: SchemaView? get() = origin.items.takeIf { isArray }

    override val allOf: List<SchemaView> get() = origin.allOf

    override val anyOf: List<SchemaView> get() = origin.anyOf

    override val oneOf: List<SchemaView> get() = origin.oneOf

    override val discriminator: String? get() = origin.discriminator.takeIf { isObject }

    override val isDeprecated: Boolean get() = origin.isDeprecated

    override val isReadOnly: Boolean get() = origin.isReadOnly

    override val isWriteOnly: Boolean get() = origin.isWriteOnly

    override val subtypes: Map<String, SchemaView> get() = origin.subtypes.takeIf { isObject }.orEmpty()

    override val dependentRequired: Map<String, List<String>>
        get() = origin.dependentRequired.takeIf { isObject }.orEmpty()

    override val conditions: Map<String, SchemaView> get() = origin.conditions

    override val details: Map<String, Any> get() = origin.details

    private fun isOnlyNull(values: List<Value>): Boolean = type == NULL && values.any { value -> value is Value.Null }

    companion object {
        fun partsOf(view: SchemaView): List<SchemaView> {
            val types = view.types.orEmpty().sorted()
            if (types.size < 2) return listOf(view)
            return types.map { type -> TypedView(view, type) }
        }
    }
}
