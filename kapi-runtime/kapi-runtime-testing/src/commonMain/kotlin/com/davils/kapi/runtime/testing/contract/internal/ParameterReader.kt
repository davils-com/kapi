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

import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.parameter.ParameterReading
import com.davils.kapi.runtime.core.parameter.QueryString
import com.davils.kapi.runtime.core.parameter.readCookie
import com.davils.kapi.runtime.core.parameter.readHeader
import com.davils.kapi.runtime.core.parameter.readRawEntries
import com.davils.kapi.runtime.core.parameter.readRawPath
import com.davils.kapi.runtime.testing.mock.RecordedRequest
import com.davils.kapi.spec.openapi.model.parameter.ParameterPlacement
import io.ktor.http.HttpHeaders

private const val COOKIE_SEPARATOR: String = "; "

private const val OPEN: Char = '['

internal class ParameterReader(
    private val context: CheckContext,
    private val request: RecordedRequest,
    path: List<Pair<String, String>>,
    shapes: List<ParameterShape>,
) {
    private val path: Map<String, String> = path.toMap()

    private val query: Map<String, List<String>> = run {
        val fields = request.url.encodedQuery
            .split('&')
            .filter(String::isNotEmpty)
        fields.groupBy({ field -> WireText.query(field.substringBefore('=')) }) { field ->
            field.substringAfter('=', missingDelimiterValue = "")
        }
    }

    private val declared: Set<String> = run {
        val queried = shapes.filter { shape -> shape.placement == ParameterPlacement.Query }
        queried.mapTo(HashSet(), ParameterShape::name)
    }

    fun read(shape: ParameterShape): ParameterReading {
        val value = context.values.shapeOf(shape)
        return when (shape.placement) {
            ParameterPlacement.Path -> shape.format.readRawPath(path[shape.name], value)
            ParameterPlacement.Query -> shape.format.readRawEntries(query, value, fieldsOf(shape))
            ParameterPlacement.Header -> shape.format.readHeader(headerOf(name = shape.name, separator = ","), value)
            ParameterPlacement.Cookie -> shape.format.readCookie(cookies(), value, fieldsOf(shape))
            ParameterPlacement.QueryString -> QueryString.read(rawQuery(), mediaTypeOf(shape))
        }
    }

    private fun fieldsOf(shape: ParameterShape): Set<String> {
        val names = context.parts.names(shape.schema)
        val others = query.keys.filter { name -> name.substringBefore(OPEN) !in declared }
        return names + others.takeIf { context.parts.isOpen(shape.schema) }.orEmpty()
    }

    private fun rawQuery(): String? = request.url.encodedQuery.takeIf(String::isNotEmpty)

    private fun mediaTypeOf(shape: ParameterShape): MediaType {
        val declared = shape.content.keys.firstOrNull()
        return declared?.let(MediaType::parseOrNull) ?: MediaType.FormUrlEncoded
    }

    private fun cookies(): String? = headerOf(name = HttpHeaders.Cookie, separator = COOKIE_SEPARATOR)

    private fun headerOf(name: String, separator: String): String? =
        request.headers.getAll(name)?.joinToString(separator)
}
