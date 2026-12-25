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

package com.davils.kapi.spec.asyncapi.validation

import com.davils.kaml.document.pointer.JsonPointer

private const val MESSAGE: String = $$"$message."

private const val FRAGMENT: Char = '#'

private const val SLASH: Char = '/'

private const val QUOTE: Char = '"'

private const val ESCAPE: Char = '\\'

private const val SEPARATOR: Char = ';'

private const val TAB: Char = '\t'

private const val DELETE: Char = '\u007F'

internal object Grammars {
    private val sources: Set<String> = setOf("header", "payload")

    private val tokenSymbols: Set<Char> = "!#$%&'*+-.^_`|~".toSet()

    private val componentSymbols: Set<Char> = setOf('.', '-', '_')

    private val identifierSymbols: Set<Char> = setOf('-', '_')

    fun isRuntimeExpression(text: String): Boolean {
        if (!text.startsWith(MESSAGE)) return false
        val rest = text.removePrefix(MESSAGE)
        val source = rest.substringBefore(FRAGMENT)
        val hasFragment = FRAGMENT in rest
        val fragment = rest.substringAfter(FRAGMENT, missingDelimiterValue = "")
        val isPointer = !hasFragment || JsonPointer.parseOrNull(fragment) != null
        return source in sources && isPointer
    }

    fun isMediaType(text: String): Boolean {
        val parts = partsOf(text)
        val type = parts.first().trimEnd(::isBlank)
        val isType = type.count { character -> character == SLASH } == 1 && type.split(SLASH).all(::isToken)
        return isType && parts.drop(1).all(::isParameter)
    }

    fun isComponentKey(text: String): Boolean =
        text.isNotEmpty() && text.all { character -> isAlphanumeric(character) || character in componentSymbols }

    fun isIdentifier(text: String): Boolean =
        text.isNotEmpty() && text.all { character -> isAlphanumeric(character) || character in identifierSymbols }

    private fun partsOf(text: String): List<String> {
        val cuts = mutableListOf<Int>()
        var isQuoted = false
        var isEscaped = false
        text.forEachIndexed { index, character ->
            val isPlain = !isEscaped
            isEscaped = isPlain && isQuoted && character == ESCAPE
            if (isPlain && character == QUOTE) isQuoted = !isQuoted
            if (!isQuoted && character == SEPARATOR) cuts += index
        }
        val starts = listOf(0) + cuts.map { cut -> cut + 1 }
        return starts.zip(cuts + text.length) { start, end -> text.substring(startIndex = start, endIndex = end) }
    }

    private fun isParameter(text: String): Boolean {
        val trimmed = text.trim(::isBlank)
        val name = trimmed.substringBefore('=')
        val value = trimmed.substringAfter('=', missingDelimiterValue = "")
        return '=' in trimmed && isToken(name) && (isQuotedString(value) || isToken(value))
    }

    private fun isQuotedString(text: String): Boolean {
        val isEnclosed = text.length > 1 && text.first() == QUOTE && text.last() == QUOTE
        if (!isEnclosed) return false
        val content = text.substring(startIndex = 1, endIndex = text.length - 1)
        var isEscaped = false
        val isValid = content.all { character ->
            val isPlain = !isEscaped
            isEscaped = isPlain && character == ESCAPE
            (character >= ' ' || character == TAB) && character != DELETE && !(isPlain && character == QUOTE)
        }
        return isValid && !isEscaped
    }

    private fun isBlank(character: Char): Boolean = character == ' ' || character == TAB

    private fun isToken(text: String): Boolean =
        text.isNotEmpty() && text.all { character -> isAlphanumeric(character) || character in tokenSymbols }

    private fun isAlphanumeric(character: Char): Boolean =
        character in 'a'..'z' || character in 'A'..'Z' || character in '0'..'9'
}
