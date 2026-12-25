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

private const val FRAGMENT: Char = '#'

private const val PARENT: String = ".."

private val dotSegments: Set<String> = setOf(".", PARENT)

internal object References {
    fun resolve(base: String, reference: String): String {
        val target = reference.trim().substringBefore(FRAGMENT)
        val whole = base.substringBefore(FRAGMENT)
        if (target.isEmpty()) return whole
        val path = target.substringBefore(QUERY)
        val query = (QUERY + QueryText.kept(target.substringAfter(QUERY))).takeIf { QUERY in target }
        return located(whole.substringBefore(QUERY), path) + query.orEmpty()
    }

    private fun withoutDots(segments: List<String>): List<String> {
        val kept = mutableListOf<String>()
        segments.forEach { segment ->
            if (segment == PARENT && kept.size > 1) kept.removeLast()
            if (segment !in dotSegments) kept += segment
        }
        if (segments.lastOrNull() in dotSegments) kept += ""
        return kept
    }

    private fun located(base: String, path: String): String {
        if (path.isEmpty()) return base
        val builder = URLBuilder(base)
        builder.takeFrom(path)
        builder.encodedPathSegments = withoutDots(builder.encodedPathSegments)
        return builder.buildString()
    }
}
