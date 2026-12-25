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

import com.davils.kapi.runtime.core.codec.form.FormUrlEncoding
import com.davils.kapi.runtime.core.parameter.ParameterValue
import com.davils.kapi.spec.core.value.NumberValue
import com.davils.kapi.spec.openapi.model.parameter.ParameterStyle
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaType
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import com.davils.kapi.runtime.core.parameter.ParameterShape as ValueShape

internal class ParameterValues(private val shapes: Shapes) {
    fun shapeOf(parameter: ParameterShape): ValueShape {
        val types = shapes.types(parameter.schema)
        val isDeep = parameter.style == ParameterStyle.DeepObject
        val items = ValueShape.Items.takeIf { SchemaType.Array in types && !isDeep }
        val fields = ValueShape.Fields.takeIf { SchemaType.Object in types || isDeep }
        return items ?: fields ?: ValueShape.Text
    }

    fun json(schema: Schema, value: ParameterValue): JsonElement = when (value) {
        is ParameterValue.Text -> {
            scalar(value.value, shapes.types(schema))
        }

        is ParameterValue.Items -> {
            JsonArray(value.values.map { text -> scalar(text, shapes.itemTypes(schema)) })
        }

        is ParameterValue.Fields -> {
            JsonObject(value.values.mapValues { [name, text] -> scalar(text, shapes.propertyTypes(schema, name)) })
        }
    }

    fun form(schema: Schema?, text: String): JsonElement? {
        val isObject = SchemaType.Object in shapes.types(schema)
        if (!isObject) return JsonPrimitive(text)
        return when (val fields = FormUrlEncoding.decode(text)) {
            is Outcome.Failure -> null
            is Outcome.Success -> JsonObject(members(schema, fields.value))
        }
    }

    private fun members(schema: Schema?, fields: List<Pair<String, String>>): Map<String, JsonElement> {
        val grouped = fields.groupBy({ [name, _] -> name }) { [_, value] -> value }
        return grouped.mapValues { [name, values] -> member(name, values, schema) }
    }

    private fun member(name: String, values: List<String>, schema: Schema?): JsonElement {
        val types = shapes.propertyTypes(schema, name)
        val isList = SchemaType.Array in types || values.size > 1
        if (!isList) return scalar(values.first(), types)
        val itemTypes = shapes.propertyItemTypes(schema, name)
        return JsonArray(values.map { text -> scalar(text, itemTypes) })
    }

    private fun scalar(text: String, types: Set<SchemaType>): JsonElement {
        val isNumeric = SchemaType.Integer in types || SchemaType.Number in types
        val parsed = NumberValue.parseOrNull(text)?.takeIf { isNumeric }
        val number = parsed?.let { found -> JsonUnquotedLiteral(found.literal) }
        val isTrue = text.toBooleanStrictOrNull()?.takeIf { SchemaType.Boolean in types }
        val flag = isTrue?.let(::JsonPrimitive)
        val isNull = text.isEmpty() && SchemaType.Null in types
        return number ?: flag ?: JsonNull.takeIf { isNull } ?: JsonPrimitive(text)
    }
}
