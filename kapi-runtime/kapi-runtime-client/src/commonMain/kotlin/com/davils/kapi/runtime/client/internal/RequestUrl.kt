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

package com.davils.kapi.runtime.client.internal

import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom

private const val QUERY: Char = '?'

private const val SEPARATOR: Char = '&'

private const val ASSIGN: Char = '='

internal object RequestUrl {
    fun place(builder: URLBuilder, url: String) {
        val query = url.substringAfter(QUERY, "")
        builder.takeFrom(url.substringBefore(QUERY))
        builder.encodedParameters.clear()
        builder.trailingQuery = QUERY in url
        if (query.isNotEmpty()) query.split(SEPARATOR).forEach { field -> append(builder, field) }
        val written = builder.buildString().substringAfter(QUERY, "")
        if (written == query) return
        builder.encodedParameters.clear()
        builder.encodedParameters.appendAll(query, emptyList())
    }

    private fun append(builder: URLBuilder, field: String) {
        val values = listOfNotNull(field.substringAfter(ASSIGN).takeIf { ASSIGN in field })
        builder.encodedParameters.appendAll(field.substringBefore(ASSIGN), values)
    }
}
