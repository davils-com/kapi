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

package com.davils.kapi.mcp.operation.internal

import com.davils.kapi.runtime.core.parameter.ParameterValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs
import kotlin.math.floor

private const val MOST_EXACT: Double = 9_007_199_254_740_992.0
private const val NUMBER_MARKS: String = ".eE"

internal object ArgumentValues {
    fun valueOf(element: JsonElement): ParameterValue? = when (element) {
        is JsonPrimitive -> ParameterValue.Text(wholeOf(element) ?: element.content)
        is JsonArray -> textsOf(element)?.let(ParameterValue::Items)
        is JsonObject -> fieldsOf(element)?.let(ParameterValue::Fields)
    }

    fun textsOf(array: JsonArray): List<String>? {
        val texts = array.mapNotNull(::textOf)
        return texts.takeIf { found -> found.size == array.size }
    }

    fun textOf(element: JsonElement): String? {
        val primitive = element as? JsonPrimitive ?: return null
        return wholeOf(primitive) ?: primitive.content.takeUnless { primitive is JsonNull }
    }

    private fun fieldsOf(members: JsonObject): Map<String, String>? {
        val present = members.filterValues { value -> value !is JsonNull }
        val fields = present.entries.mapNotNull { [name, value] -> textOf(value)?.let { text -> name to text } }
        return fields.toMap().takeIf { found -> found.size == present.size }
    }

    private fun wholeOf(primitive: JsonPrimitive): String? {
        val isMarked = !primitive.isString && primitive.content.any { char -> char in NUMBER_MARKS }
        val number = primitive.doubleOrNull?.takeIf { isMarked } ?: return null
        val isWhole = floor(number) == number && abs(number) < MOST_EXACT
        return "${number.toLong()}".takeIf { isWhole }
    }
}
