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

import com.davils.kapi.runtime.core.header.FieldSyntax
import com.davils.kore.core.annotation.DavilsInternal

private const val DPOP: String = "dpop"

private const val ERROR: String = "error"

private const val QUOTE: Char = '"'

private const val ESCAPE: Char = '\\'

@OptIn(DavilsInternal::class)
internal object Challenges {
    fun dpopError(lines: List<String>): String? = lines.firstNotNullOfOrNull(::errorIn)

    private fun errorIn(line: String): String? {
        var isDpop = false
        val errors = itemsOf(line).mapNotNull { item ->
            val token = item.takeWhile(FieldSyntax::isTokenChar)
            val rest = item.substring(token.length).trimStart()
            val isScheme = token.isNotEmpty() && !rest.startsWith('=')
            if (isScheme) isDpop = token.equals(DPOP, ignoreCase = true)
            val parameter = rest.takeIf { isScheme } ?: item
            val isError = '=' in parameter && nameOf(parameter).equals(ERROR, ignoreCase = true)
            valueOf(parameter).takeIf { isDpop && isError }
        }
        return errors.firstOrNull()
    }

    private fun nameOf(parameter: String): String = parameter.substringBefore('=').trimEnd()

    private fun valueOf(parameter: String): String {
        val raw = parameter.substringAfter('=').trim()
        val quoted = raw.takeIf { text -> text.length > 1 && text.first() == QUOTE && text.last() == QUOTE }
        return quoted?.run { unescaped(substring(startIndex = 1, endIndex = lastIndex)) } ?: raw
    }

    private fun unescaped(text: String): String = buildString {
        var isEscaped = false
        text.forEach { char ->
            isEscaped = char == ESCAPE && !isEscaped
            if (!isEscaped) append(char)
        }
    }

    private fun itemsOf(line: String): List<String> {
        val items = mutableListOf(StringBuilder())
        var isQuoted = false
        var isEscaped = false
        line.forEach { char ->
            if (char == QUOTE && !isEscaped) isQuoted = !isQuoted
            isEscaped = isQuoted && char == ESCAPE && !isEscaped
            val isSeparator = char == ',' && !isQuoted
            if (isSeparator) items += StringBuilder()
            if (!isSeparator) items.last().append(char)
        }
        return items.map { item -> item.trim().toString() }
    }
}
