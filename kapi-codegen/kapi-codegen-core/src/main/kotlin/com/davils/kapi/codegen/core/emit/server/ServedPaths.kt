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

package com.davils.kapi.codegen.core.emit.server

private const val NAME_SYMBOLS: String = "_-."

private const val RESERVED: String = "*?#"

private const val MOST_LENGTH: Int = 2_048

internal object ServedPaths {
    fun isServed(path: String): Boolean {
        val isShaped = path.startsWith('/') && path.length <= MOST_LENGTH
        return isShaped && path.none(::isRefused) && path.split('/').all(::isSegment)
    }

    private fun isSegment(segment: String): Boolean {
        val opened = segment.count { character -> character == '{' }
        val closed = segment.count { character -> character == '}' }
        val parts = segment.split('{').drop(1)
        val names = parts.map { part -> part.substringBefore('}', missingDelimiterValue = "") }
        return opened == closed && names.all(::isName)
    }

    private fun isName(name: String): Boolean = name.isNotEmpty() && name.all(::isNameCharacter)

    private fun isNameCharacter(character: Char): Boolean {
        val isLetter = character in 'a'..'z' || character in 'A'..'Z'
        return isLetter || character in '0'..'9' || character in NAME_SYMBOLS
    }

    private fun isRefused(character: Char): Boolean =
        character in RESERVED || character.isWhitespace() || character.code < ' '.code
}
