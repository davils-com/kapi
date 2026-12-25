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

import com.davils.kapi.runtime.core.internal.PercentCoding
import com.davils.kapi.runtime.core.parameter.internal.UriEncoding

private const val ESCAPE_LENGTH: Int = 3

private const val RADIX: Int = 16

private const val FIRST_CELL: Char = '\uE000'

private const val LAST_CELL: Char = '\uE0FF'

internal object SegmentSpelling {
    fun cells(text: String): String {
        val ascii = PercentCoding.encode(text, isKept = { true })
        val out = StringBuilder(ascii.length)
        var index = 0
        while (index < ascii.length) {
            val cell = cellOrNull(ascii, index)
            out.append(cell ?: ascii[index])
            index += cell?.let { ESCAPE_LENGTH } ?: 1
        }
        return out.toString()
    }

    fun text(cells: String): String = cells.map(::spelled).joinToString("")

    private fun cellOrNull(ascii: String, index: Int): Char? {
        if (!PercentCoding.isEscape(ascii, index)) return null
        val octet = ascii.substring(startIndex = index + 1, endIndex = index + ESCAPE_LENGTH).toInt(RADIX)
        val char = octet.toChar()
        return char.takeIf(UriEncoding::isUnreserved) ?: (FIRST_CELL + octet)
    }

    private fun spelled(cell: Char): String {
        if (cell !in FIRST_CELL..LAST_CELL) return cell.toString()
        val octet = (cell - FIRST_CELL).toString(RADIX)
        return "%" + octet.uppercase().padStart(length = 2, padChar = '0')
    }
}
