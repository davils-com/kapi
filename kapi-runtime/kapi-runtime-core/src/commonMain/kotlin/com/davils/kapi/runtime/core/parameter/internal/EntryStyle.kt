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

package com.davils.kapi.runtime.core.parameter.internal

import com.davils.kapi.runtime.core.parameter.ParameterEntry
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterReading
import com.davils.kapi.runtime.core.parameter.ParameterShape
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import com.davils.kapi.runtime.core.parameter.ParameterValue
import com.davils.kore.core.annotation.DavilsInternal

private const val OPEN: Char = '['

private const val CLOSE: Char = ']'

private const val ENCODED_COMMA: String = "%2C"

internal object EntryStyle {
    fun entries(format: ParameterFormat, value: ParameterValue): List<ParameterEntry> = when (value) {
        is ParameterValue.Text -> listOf(ParameterEntry(name = format.name, value = value.value))
        is ParameterValue.Items -> items(format, value.values)
        is ParameterValue.Fields -> fields(format, value)
    }

    fun isJoined(format: ParameterFormat, value: ParameterValue): Boolean = when (value) {
        is ParameterValue.Text -> false
        is ParameterValue.Items -> !format.isExploded
        is ParameterValue.Fields -> !format.isExploded && format.style != ParameterStyle.DeepObject
    }

    fun separator(style: ParameterStyle): String = when (style) {
        ParameterStyle.SpaceDelimited -> " "

        ParameterStyle.PipeDelimited -> "|"

        ParameterStyle.Simple,
        ParameterStyle.Label,
        ParameterStyle.Matrix,
        ParameterStyle.Form,
        ParameterStyle.DeepObject,
        ParameterStyle.Cookie,
        -> Delimited.COMMA
    }

    fun encodedJoin(parts: List<String>, encode: (String) -> String): String =
        parts.joinToString(Delimited.COMMA) { part ->
            encode(part).replace(oldValue = Delimited.COMMA, newValue = ENCODED_COMMA)
        }

    fun read(
        format: ParameterFormat,
        entries: Map<String, List<String>>,
        shape: ParameterShape,
        names: Set<String>,
        decode: (String) -> String? = { text -> text },
    ): ParameterReading = when (shape) {
        ParameterShape.Text -> single(entries[format.name]) { text -> decode(text)?.let(ParameterValue::Text) }
        ParameterShape.Items -> items(format, entries, decode)
        ParameterShape.Fields -> fields(format = format, entries = entries, names = names, decode = decode)
    }

    private fun items(format: ParameterFormat, values: List<String>): List<ParameterEntry> {
        if (format.isExploded) return values.map { item -> ParameterEntry(name = format.name, value = item) }
        return joined(format, values)
    }

    private fun fields(format: ParameterFormat, value: ParameterValue.Fields): List<ParameterEntry> {
        val isDeep = format.style == ParameterStyle.DeepObject
        if (!isDeep && !format.isExploded) return joined(format, Delimited.parts(value, isExploded = false))
        return value.values.map { [key, item] -> ParameterEntry(name = keyOf(format, key, isDeep), value = item) }
    }

    private fun keyOf(format: ParameterFormat, key: String, isDeep: Boolean): String {
        if (isDeep) return format.name + OPEN + key + CLOSE
        return key
    }

    private fun joined(format: ParameterFormat, parts: List<String>): List<ParameterEntry> {
        if (parts.isEmpty()) return emptyList()
        val separator = separator(format.style)
        val entry = ParameterEntry(
            name = format.name,
            value = parts.joinToString(separator),
            encodedValue = encodedJoin(parts, UriEncoding::encode).takeIf { separator == Delimited.COMMA },
        )
        return listOf(entry)
    }

    private fun single(values: List<String>?, read: (String) -> ParameterValue?): ParameterReading {
        if (values == null) return ParameterReading.Absent
        val value = values.singleOrNull()?.let(read)
        return value.toReading()
    }

    private fun items(
        format: ParameterFormat,
        entries: Map<String, List<String>>,
        decode: (String) -> String?,
    ): ParameterReading {
        val values = entries[format.name]
        val exploded = values?.takeIf { format.isExploded }
        if (exploded != null) return explodedItems(exploded, decode)
        return single(values) { text -> joinedItems(format, text, decode) }
    }

    private fun joinedItems(format: ParameterFormat, text: String, decode: (String) -> String?): ParameterValue? {
        if (text.isEmpty()) return ParameterValue.Items(listOf(text))
        return delimited(format = format, text = text, shape = ParameterShape.Items, decode = decode)
    }

    private fun explodedItems(values: List<String>, decode: (String) -> String?): ParameterReading {
        val bounded = values.takeIf { found -> found.size <= Delimited.MAX_PARTS }
        return bounded?.let { found -> Delimited.items(found, decode) }.toReading()
    }

    private fun fields(
        format: ParameterFormat,
        entries: Map<String, List<String>>,
        names: Set<String>,
        decode: (String) -> String?,
    ): ParameterReading {
        val isDeep = format.style == ParameterStyle.DeepObject
        val isJoined = !isDeep && !format.isExploded
        if (!isJoined) {
            return spread(members(format = format, entries = entries, names = names, isDeep = isDeep), decode)
        }
        return single(entries[format.name]) { text ->
            delimited(format = format, text = text, shape = ParameterShape.Fields, decode = decode)
        }
    }

    private fun delimited(
        format: ParameterFormat,
        text: String,
        shape: ParameterShape,
        decode: (String) -> String?,
    ): ParameterValue? {
        val separator = separator(format.style)
        val isCommaSeparated = separator == Delimited.COMMA
        val source = text.takeIf { isCommaSeparated } ?: decode(text)
        return source?.let { found ->
            Delimited.value(
                text = found,
                shape = shape,
                separator = separator,
                isExploded = false,
                decode = decode.takeIf { isCommaSeparated } ?: { part -> part },
            )
        }
    }

    private fun members(
        format: ParameterFormat,
        entries: Map<String, List<String>>,
        names: Set<String>,
        isDeep: Boolean,
    ): Map<String, List<String>> {
        if (!isDeep) return entries.filterKeys { key -> key in names }
        val prefix = format.name + OPEN
        val deep = entries.filterKeys { key -> key.startsWith(prefix) && key.endsWith(CLOSE) }
        return deep.mapKeys { [key, _] -> key.substring(startIndex = prefix.length, endIndex = key.length - 1) }
    }

    private fun spread(members: Map<String, List<String>>, decode: (String) -> String?): ParameterReading {
        if (members.isEmpty()) return ParameterReading.Absent
        val isPlain = members.all { [key, values] -> values.size == 1 && OPEN !in key && CLOSE !in key }
        val texts = members.takeIf { isPlain }?.mapValues { [_, values] -> decode(values.first()) }
        val fields = texts?.mapNotNull { [key, text] -> text?.let { found -> key to found } }
        val complete = fields?.takeIf { found -> found.size == members.size }
        return complete?.let { found -> ParameterValue.Fields(found.toMap()) }.toReading()
    }
}
