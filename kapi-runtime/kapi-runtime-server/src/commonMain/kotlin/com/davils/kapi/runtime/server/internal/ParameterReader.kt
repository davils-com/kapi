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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterReading
import com.davils.kapi.runtime.core.parameter.ParameterShape
import com.davils.kapi.runtime.core.parameter.readCookie
import com.davils.kapi.runtime.core.parameter.readHeader
import com.davils.kapi.runtime.core.parameter.readPath
import com.davils.kapi.runtime.core.parameter.readRawEntries
import com.davils.kapi.runtime.core.parameter.readRawPath
import com.davils.kapi.runtime.server.request.Place
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap

private const val COOKIE: String = "cookie"

private const val FIELD_SEPARATOR: Char = '&'

private const val ASSIGN: Char = '='

internal class ParameterReader(private val request: Request) {
    private val entries: Map<String, List<String>> by lazy { grouped(request.query.zip(rawValues(request))) }

    fun read(
        place: Place,
        format: ParameterFormat,
        shape: ParameterShape,
        fields: Set<String> = emptySet(),
    ): ParameterReading = when (place) {
        Place.Path -> {
            path(format, shape)
        }

        Place.Query -> {
            format.readRawEntries(entries = entries, shape = shape, fields = fields)
        }

        Place.Header -> {
            format.readHeader(joined(name = format.name, separator = ", "), shape)
        }

        Place.Cookie -> {
            format.readCookie(
                header = joined(name = COOKIE, separator = "; "),
                shape = shape,
                fields = fields,
            )
        }
    }

    private fun path(format: ParameterFormat, shape: ParameterShape): ParameterReading {
        val raw = request.pathValues.raw[format.name]
        return raw?.let { text -> format.readRawPath(text, shape) }
            ?: format.readPath(request.pathParameters[format.name], shape)
    }

    private fun joined(name: String, separator: String): String? {
        val values = request.headers.all(name)
        return values.joinToString(separator).takeIf { values.isNotEmpty() }
    }

    private fun rawValues(request: Request): List<String> {
        val query = request.rawQuery.orEmpty()
        val fields = query.split(FIELD_SEPARATOR).filter(String::isNotEmpty)
        return fields.map { field -> field.substringAfter(ASSIGN, "") }
    }

    private fun grouped(query: List<Pair<Pair<String, String>, String>>): Map<String, List<String>> {
        val grouped = OrderedMap<String, MutableList<String>>()
        query.forEach { [field, raw] -> grouped.getOrPut(field.first) { mutableListOf() } += raw }
        return grouped.entries.toMap()
    }
}
