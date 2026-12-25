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

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder

private val bytes: LongRange = Byte.MIN_VALUE.toLong()..Byte.MAX_VALUE.toLong()

private val shorts: LongRange = Short.MIN_VALUE.toLong()..Short.MAX_VALUE.toLong()

private val ints: LongRange = Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()

private val longs: LongRange = Long.MIN_VALUE..Long.MAX_VALUE

@OptIn(ExperimentalSerializationApi::class)
internal class CheckedDecoder(private val decoder: Decoder) : Decoder by decoder {
    override fun decodeByte(): Byte = XmlNumbers.long(decoder.decodeString(), bytes).toByte()

    override fun decodeShort(): Short = XmlNumbers.long(decoder.decodeString(), shorts).toShort()

    override fun decodeInt(): Int = XmlNumbers.long(decoder.decodeString(), ints).toInt()

    override fun decodeLong(): Long = XmlNumbers.long(decoder.decodeString(), longs)

    override fun decodeFloat(): Float = XmlNumbers.float(decoder.decodeString())

    override fun decodeDouble(): Double = XmlNumbers.double(decoder.decodeString())

    override fun decodeInline(descriptor: SerialDescriptor): Decoder = of(descriptor, decoder.decodeInline(descriptor))

    override fun beginStructure(descriptor: SerialDescriptor): CompositeDecoder =
        CheckedStructureDecoder(decoder.beginStructure(descriptor))

    override fun <T> decodeSerializableValue(deserializer: DeserializationStrategy<T>): T =
        decoder.decodeSerializableValue(CheckedDeserializer.of(deserializer))

    override fun <T : Any> decodeNullableSerializableValue(deserializer: DeserializationStrategy<T?>): T? =
        decoder.decodeNullableSerializableValue(CheckedDeserializer.of(deserializer))

    companion object {
        fun of(descriptor: SerialDescriptor, decoder: Decoder): Decoder {
            if (XmlNumbers.isUnsigned(descriptor)) return UnsignedDecoder(decoder)
            return CheckedDecoder(decoder)
        }
    }
}
