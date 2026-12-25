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

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.QueryField
import com.davils.kapi.runtime.core.parameter.ParameterEntry
import com.davils.kore.core.annotation.DavilsInternal
import io.ktor.http.URLBuilder
import io.ktor.http.encodeURLParameter

private const val SEPARATOR: String = "&"

private const val ASSIGN: String = "="

private const val QUERY: Char = '?'

private const val FRAGMENT: Char = '#'

private const val ESCAPE: Char = '%'

private const val ESCAPE_LENGTH: Int = 3

private const val QUERY_SYMBOLS: String = ":/?[]@!$&'()*+,;="

private const val UNRESERVED_SYMBOLS: String = "-._~"

private const val HEX: String = "0123456789ABCDEF"

private const val NIBBLE: Int = 4

private const val LOW_NIBBLE: Int = 0x0F

private const val BYTE: Int = 0xFF

internal object QueryText {
    fun encoded(text: String): String? {
        if (!isWellFormed(text)) return null
        return octets(text)
    }

    fun kept(text: String): String {
        val out = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val isTriple = isEscape(text, index)
            val isPair = text[index].isHighSurrogate() && index + 1 < text.length
            val length = ESCAPE_LENGTH.takeIf { isTriple } ?: 2.takeIf { isPair } ?: 1
            val part = text.substring(startIndex = index, endIndex = index + length)
            val isKept = isTriple || part.all { char -> isUnreserved(char) || char in QUERY_SYMBOLS }
            out.append(part.takeIf { isKept } ?: octets(part))
            index += length
        }
        return out.toString()
    }

    fun built(url: String, call: Call): String {
        val whole = url.trim().substringBefore(FRAGMENT)
        val located = URLBuilder(whole.substringBefore(QUERY)).buildString()
        val own = kept(whole.substringAfter(QUERY, ""))
        val parts = listOf(own, call.queryString.orEmpty()) + call.queryFields.map(::fieldOf)
        val query = parts.filter(String::isNotEmpty).joinToString(SEPARATOR)
        val isQueried = QUERY in whole || query.isNotEmpty()
        return (located + QUERY + query).takeIf { isQueried } ?: located
    }

    private fun fieldOf(field: QueryField): String {
        val encoded = field.encoded ?: return plain(field.entry)
        return encoded.name + ASSIGN + encoded.value
    }

    private fun plain(entry: ParameterEntry): String = entry.name.encodeURLParameter() + ASSIGN + valueOf(entry)

    private fun valueOf(entry: ParameterEntry): String =
        entry.encodedValue ?: entry.value.encodeURLParameter(spaceToPlus = true)

    private fun isEscape(text: String, index: Int): Boolean {
        val isWhole = text[index] == ESCAPE && index + ESCAPE_LENGTH <= text.length
        return isWhole && isHexDigit(text[index + 1]) && isHexDigit(text[index + 2])
    }

    private fun isHexDigit(char: Char): Boolean = char in '0'..'9' || char in 'a'..'f' || char in 'A'..'F'

    private fun octets(text: String): String =
        text.encodeToByteArray().joinToString(separator = "") { byte -> escaped(byte.toInt() and BYTE) }

    private fun escaped(value: Int): String {
        val char = value.toChar()
        if (isUnreserved(char)) return char.toString()
        return "%" + HEX[value shr NIBBLE] + HEX[value and LOW_NIBBLE]
    }

    private fun isUnreserved(char: Char): Boolean =
        char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in UNRESERVED_SYMBOLS

    fun isWellFormed(text: String): Boolean {
        var index = 0
        var isValid = true
        while (index < text.length && isValid) {
            val char = text[index]
            val isPair = char.isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()
            isValid = isPair || !char.isSurrogate()
            index += 2.takeIf { isPair } ?: 1
        }
        return isValid
    }
}
