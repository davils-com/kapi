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

import com.davils.kore.core.failure.isolated
import kotlinx.io.bytestring.buildByteString

private const val DIGITS: Int = 2

private const val HEX: Int = 16

internal object PercentText {
    fun decodeOrNull(text: String): String? {
        val pieces = text.split('%')
        val escaped = pieces.drop(1)
        if (!escaped.all(::startsWithDigits)) return null
        val bytes = buildByteString {
            append(pieces.first().encodeToByteArray())
            escaped.forEach { piece ->
                append(byteOf(piece.take(DIGITS)))
                append(piece.drop(DIGITS).encodeToByteArray())
            }
        }
        val decoded = isolated { bytes.toByteArray().decodeToString(throwOnInvalidSequence = true) }
        return decoded.getOrNull()
    }

    private fun startsWithDigits(piece: String): Boolean = piece.length >= DIGITS && piece.take(DIGITS).all(::isDigit)

    private fun byteOf(digits: String): Byte = digits.toInt(HEX).toByte()

    private fun isDigit(char: Char): Boolean = char in '0'..'9' || char in 'a'..'f' || char in 'A'..'F'
}
