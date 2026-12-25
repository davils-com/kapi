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

@OptIn(ExperimentalSerializationApi::class)
internal class CheckedStructureDecoder(private val decoder: CompositeDecoder) : CompositeDecoder by decoder {
    override fun decodeByteElement(descriptor: SerialDescriptor, index: Int): Byte =
        item(descriptor, index).decodeByte()

    override fun decodeShortElement(descriptor: SerialDescriptor, index: Int): Short =
        item(descriptor, index).decodeShort()

    override fun decodeIntElement(descriptor: SerialDescriptor, index: Int): Int = item(descriptor, index).decodeInt()

    override fun decodeLongElement(descriptor: SerialDescriptor, index: Int): Long =
        item(descriptor, index).decodeLong()

    override fun decodeFloatElement(descriptor: SerialDescriptor, index: Int): Float =
        item(descriptor, index).decodeFloat()

    override fun decodeDoubleElement(descriptor: SerialDescriptor, index: Int): Double =
        item(descriptor, index).decodeDouble()

    override fun decodeInlineElement(descriptor: SerialDescriptor, index: Int): Decoder =
        CheckedDecoder.of(descriptor.getElementDescriptor(index), decoder.decodeInlineElement(descriptor, index))

    override fun <T> decodeSerializableElement(
        descriptor: SerialDescriptor,
        index: Int,
        deserializer: DeserializationStrategy<T>,
        previousValue: T?,
    ): T = decoder.decodeSerializableElement(
        descriptor = descriptor,
        index = index,
        deserializer = CheckedDeserializer.of(deserializer),
        previousValue = previousValue,
    )

    override fun <T : Any> decodeNullableSerializableElement(
        descriptor: SerialDescriptor,
        index: Int,
        deserializer: DeserializationStrategy<T?>,
        previousValue: T?,
    ): T? = decoder.decodeNullableSerializableElement(
        descriptor = descriptor,
        index = index,
        deserializer = CheckedDeserializer.of(deserializer),
        previousValue = previousValue,
    )

    private fun item(descriptor: SerialDescriptor, index: Int): Decoder =
        CheckedDecoder(decoder.decodeInlineElement(descriptor, index))
}
