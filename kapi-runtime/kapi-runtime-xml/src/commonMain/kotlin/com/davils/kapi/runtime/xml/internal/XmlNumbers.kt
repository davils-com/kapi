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

package com.davils.kapi.runtime.xml.internal

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.parseDecimalOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor

private const val PLUS: String = "+"

private const val SIGNS: String = "+-"

internal object XmlNumbers {
    private val unsigned: Set<SerialDescriptor> = setOf(
        UByte.serializer().descriptor,
        UShort.serializer().descriptor,
        UInt.serializer().descriptor,
        ULong.serializer().descriptor,
    )

    fun isUnsigned(descriptor: SerialDescriptor): Boolean = descriptor in unsigned

    fun double(text: String): Double = parseDecimalOrNull(bare(text)) ?: refuse()

    fun float(text: String): Float = finite(double(text).toFloat())

    fun long(text: String, range: LongRange): Long {
        val number = wholeOrNull(text)?.toLongOrNull()
        return number?.takeIf { found -> found in range } ?: refuse()
    }

    fun unsigned(text: String, most: ULong): ULong {
        val number = wholeOrNull(text)?.toULongOrNull()
        return number?.takeIf { found -> found <= most } ?: refuse()
    }

    fun finite(number: Double): Double = number.takeIf(Double::isFinite) ?: refuse()

    fun finite(number: Float): Float = number.takeIf(Float::isFinite) ?: refuse()

    private fun bare(text: String): String {
        val token = text.trim()
        val digits = token.removePrefix(PLUS)
        val isSignedTwice = digits != token && digits.firstOrNull()?.let { char -> char in SIGNS } == true
        return token.takeIf { isSignedTwice } ?: digits
    }

    private fun wholeOrNull(text: String): String? {
        val number = bare(text)
        return number.takeIf { number.removePrefix("-").all { char -> char in '0'..'9' } }
    }

    private fun refuse(): Nothing = throw SerializationException("A number of the content does not fit its type")
}
