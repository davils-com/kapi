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

package com.davils.kapi.runtime.core.path.internal

internal class SegmentMatcher(parts: List<SegmentPart>, spell: (String) -> String) {
    private val prefix: String = literal(parts.first(), spell)

    private val suffix: String = literal(parts.last(), spell)

    private val names: List<String> = parts.filter(SegmentPart::isName).map(SegmentPart::text)

    private val between: List<String> = run {
        val inner = parts.filterIndexed { index, part -> index in 1..<parts.lastIndex && !part.isName }
        inner.map { part -> literal(part, spell) }
    }

    fun match(text: String): List<Pair<String, String>>? {
        val isLongEnough = text.length >= prefix.length + suffix.length
        val isFramed = isLongEnough && text.startsWith(prefix) && text.endsWith(suffix)
        if (!isFramed) return null
        val inner = text.substring(startIndex = prefix.length, endIndex = text.length - suffix.length)
        val values = valuesOf(inner)
        return names.zip(values).takeIf { values.size == names.size && values.none(String::isEmpty) }
    }

    private fun literal(part: SegmentPart, spell: (String) -> String): String {
        if (part.isName) return ""
        return spell(part.text)
    }

    private fun valuesOf(inner: String): List<String> {
        val values = mutableListOf<String>()
        var rest = inner
        between.forEach { literal ->
            val end = rest.indexOf(literal, startIndex = 1)
            if (end > 0) {
                values += rest.substring(startIndex = 0, endIndex = end)
                rest = rest.substring(startIndex = end + literal.length)
            }
        }
        values += rest
        return values
    }
}
