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

package com.davils.kapi.runtime.xml.internal

import kotlinx.serialization.encoding.Decoder

internal class UnsignedDecoder(private val decoder: Decoder) : Decoder by decoder {
    override fun decodeByte(): Byte = number(UByte.MAX_VALUE.toULong()).toByte()

    override fun decodeShort(): Short = number(UShort.MAX_VALUE.toULong()).toShort()

    override fun decodeInt(): Int = number(UInt.MAX_VALUE.toULong()).toInt()

    override fun decodeLong(): Long = number(ULong.MAX_VALUE).toLong()

    private fun number(most: ULong): ULong = XmlNumbers.unsigned(decoder.decodeString(), most)
}
