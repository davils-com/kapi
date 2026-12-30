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

package com.davils.kapi.mcp.core.internal

private const val RESERVED: String = "/?#"

internal class TemplateMatch(private val parts: List<TemplatePart>, private val uri: String) {
    private val found: LinkedHashMap<String, String> = LinkedHashMap()

    fun values(): Map<String, String>? {
        val end = parts.foldIndexed<TemplatePart, Int?>(0) { index, start, part ->
            start?.let { position -> endOf(part, position, index) }
        }
        return found.takeIf { end == uri.length }
    }

    private fun endOf(part: TemplatePart, start: Int, index: Int): Int? = when (part) {
        is TemplatePart.Literal -> (start + part.text.length).takeIf { uri.startsWith(part.text, start) }
        is TemplatePart.Variable -> variable(part, start, stopAfter(index, start))
        is TemplatePart.Query -> query(part, start)
    }

    private fun stopAfter(index: Int, start: Int): Int = when (val next = parts.getOrNull(index + 1)) {
        is TemplatePart.Literal -> literalAfter(next.text, start, isLast = index + 2 == parts.size)
        is TemplatePart.Query -> uri.indexOf('?', start).takeIf { stop -> stop >= 0 } ?: uri.length
        is TemplatePart.Variable, null -> uri.length
    }

    private fun literalAfter(text: String, start: Int, isLast: Boolean): Int {
        if (!isLast) return uri.indexOf(text, start)
        return (uri.length - text.length).takeIf { uri.endsWith(text) } ?: -1
    }

    private fun variable(part: TemplatePart.Variable, start: Int, stop: Int): Int? {
        if (stop <= start) return null
        val text = uri.substring(startIndex = start, endIndex = stop)
        val isAllowed = part.isReserved || text.none { char -> char in RESERVED }
        return stop.takeIf { isAllowed && keep(part.name, text) }
    }

    private fun query(part: TemplatePart.Query, start: Int): Int? {
        if (start == uri.length) return start
        val pairs = uri.substring(start + 1).split('&')
        val isRead = uri[start] == '?' &&
            pairs.all { pair ->
                val name = pair.substringBefore('=')
                name in part.names && name !in found && keep(name, pair.substringAfter('=', ""))
            }
        return uri.length.takeIf { isRead }
    }

    private fun keep(name: String, text: String): Boolean {
        val value = PercentText.decodeOrNull(text) ?: return false
        found[name] = value
        return true
    }
}
