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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kapi.runtime.core.internal.FieldGrammar
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.parseDecimalOrNull

private const val MALFORMED: Int = -1

private const val MOST_DIGITS: Int = 20

private const val ZERO: Char = '0'

private const val MINUS: String = "-"

private const val POINT: Char = '.'

private const val EXPONENTS: String = "eE"

private const val SIGNS: String = "+-"

internal object JsonNumbers {
    fun isNumber(text: String): Boolean {
        val start = MINUS.length.takeIf { text.startsWith(MINUS) } ?: 0
        val end = digits(text, start)
        val hasLeadingZero = end - start > 1 && text[start] == ZERO
        return !hasLeadingZero && exponent(text, fraction(text, end)) == text.length
    }

    fun isFinite(number: String): Boolean = parseDecimalOrNull(number) != null

    fun integerOrNull(number: String): String? {
        val mantissa = number.removePrefix(MINUS).takeWhile { char -> char !in EXPONENTS }
        val exponent = number.substringAfterLast(EXPONENTS.first(), number.substringAfterLast(EXPONENTS.last(), "0"))
        val fraction = mantissa.substringAfter(POINT, missingDelimiterValue = "")
        val digits = mantissa.replace(oldValue = POINT.toString(), newValue = "").trimStart(ZERO)
        val scale = exponent.toIntOrNull()?.minus(fraction.length)
        if (digits.isEmpty() || scale == null) return ZERO.toString().takeIf { digits.isEmpty() }
        return scaled(digits, scale)?.let { whole -> MINUS.takeIf(number::startsWith).orEmpty() + whole }
    }

    fun guarded(number: String): String {
        val mantissa = number.takeWhile { char -> char !in EXPONENTS }
        val isWhole = POINT !in mantissa
        val isLong = mantissa.toLongOrNull() != null || mantissa.toULongOrNull() != null
        if (!isWhole || isLong) return number
        return "$mantissa.0${number.removePrefix(mantissa)}"
    }

    private fun scaled(digits: String, scale: Int): String? {
        val length = digits.length + scale
        if (length !in 1..MOST_DIGITS) return null
        val whole = digits.take(length)
        val rest = digits.drop(length)
        return whole.padEnd(length, ZERO).takeIf { rest.all { digit -> digit == ZERO } }
    }

    private fun fraction(text: String, at: Int): Int {
        if (text.getOrNull(at) != POINT) return at
        return digits(text, at + 1)
    }

    private fun exponent(text: String, at: Int): Int {
        val isPresent = text.getOrNull(at)?.let { char -> char in EXPONENTS } ?: false
        if (!isPresent) return at
        val isSigned = text.getOrNull(at + 1)?.let { char -> char in SIGNS } ?: false
        val sign = 1.takeIf { isSigned } ?: 0
        return digits(text, at + 1 + sign)
    }

    private fun digits(text: String, at: Int): Int {
        if (at < 0) return MALFORMED
        var end = at
        while (end < text.length && FieldGrammar.isDigit(text[end])) end += 1
        return end.takeIf { end > at } ?: MALFORMED
    }
}
