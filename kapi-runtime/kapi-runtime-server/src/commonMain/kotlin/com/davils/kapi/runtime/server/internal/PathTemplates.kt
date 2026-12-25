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

import com.davils.kapi.runtime.core.header.FieldSyntax
import com.davils.kapi.runtime.core.path.PathSegment
import com.davils.kapi.runtime.core.path.PathTemplate
import com.davils.kore.core.annotation.DavilsInternal

private const val NAME_SYMBOLS: String = "_-."

private const val MOST_TEMPLATE_LENGTH: Int = 2_048

internal object PathTemplates {
    fun isMethod(text: String): Boolean = FieldSyntax.isToken(text)

    fun isTemplate(text: String): Boolean {
        val isShaped = text.startsWith('/') && text.length <= MOST_TEMPLATE_LENGTH && '?' !in text && '#' !in text
        return isShaped && text.none(::isSpecial) && parseOrNull(text) != null
    }

    fun parse(text: String): PathRoute = PathRoute(requireNotNull(parseOrNull(text)) { "The path is no template" })

    private fun parseOrNull(text: String): PathTemplate? {
        val template = PathTemplate.parseOrNull(text) ?: return null
        val names = template.segments.flatMap(PathSegment::names)
        return template.takeIf { names.all { name -> name.all(::isNameChar) } }
    }

    private fun isSpecial(char: Char): Boolean = char == '*' || char.isWhitespace() || char.code < ' '.code

    private fun isNameChar(char: Char): Boolean = isAsciiLetterOrDigit(char) || char in NAME_SYMBOLS

    private fun isAsciiLetterOrDigit(char: Char): Boolean = char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9'
}
