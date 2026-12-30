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

private const val OPERATORS: String = "+/?"

internal object TemplateReader {
    fun partsOf(text: String): List<TemplatePart>? {
        val parts = mutableListOf<TemplatePart>()
        var position = 0
        while (position < text.length) {
            val open = indexOrEnd(text, '{', position)
            val close = indexOrEnd(text, '}', position)
            val expression = expressionAt(text, open, close)
            val isBroken = close < open || (open < text.length && expression == null)
            if (isBroken) return null
            if (open > position) parts += TemplatePart.Literal(text.substring(startIndex = position, endIndex = open))
            parts += expression.orEmpty()
            position = close + 1
        }
        return parts
    }

    private fun indexOrEnd(text: String, mark: Char, start: Int): Int =
        text.indexOf(mark, start).takeIf { index -> index >= 0 } ?: text.length

    private fun expressionAt(text: String, open: Int, close: Int): List<TemplatePart>? {
        if (open >= close || close == text.length) return null
        val body = text.substring(startIndex = open + 1, endIndex = close)
        val operator = body.firstOrNull()?.takeIf { char -> char in OPERATORS }
        val names = body.drop(listOfNotNull(operator).size).split(',')
        val isAllowed = names.all(::isVariable) && (names.size == 1 || operator == '?')
        return partsOf(operator, names).takeIf { isAllowed }
    }

    private fun partsOf(operator: Char?, names: List<String>): List<TemplatePart> {
        if (operator == '?') return listOf(TemplatePart.Query(names))
        val variable = TemplatePart.Variable(names.first(), isReserved = operator == '+')
        val slash = TemplatePart.Literal("/").takeIf { operator == '/' }
        return listOfNotNull(slash, variable)
    }

    private fun isVariable(name: String): Boolean = name.split('.').all { section ->
        section.isNotEmpty() &&
            section.all { char ->
                char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char == '_'
            }
    }
}
