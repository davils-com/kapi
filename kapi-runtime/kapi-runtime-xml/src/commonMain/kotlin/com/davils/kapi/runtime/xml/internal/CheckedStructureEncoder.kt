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

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.CompositeEncoder
import kotlinx.serialization.encoding.Encoder

@OptIn(ExperimentalSerializationApi::class)
internal class CheckedStructureEncoder(private val encoder: CompositeEncoder) : CompositeEncoder by encoder {
    override fun encodeFloatElement(descriptor: SerialDescriptor, index: Int, value: Float) {
        encoder.encodeFloatElement(descriptor, index, XmlNumbers.finite(value))
    }

    override fun encodeDoubleElement(descriptor: SerialDescriptor, index: Int, value: Double) {
        encoder.encodeDoubleElement(descriptor, index, XmlNumbers.finite(value))
    }

    override fun encodeInlineElement(descriptor: SerialDescriptor, index: Int): Encoder =
        CheckedEncoder.of(descriptor.getElementDescriptor(index), encoder.encodeInlineElement(descriptor, index))

    override fun <T> encodeSerializableElement(
        descriptor: SerialDescriptor,
        index: Int,
        serializer: SerializationStrategy<T>,
        value: T,
    ) {
        encoder.encodeSerializableElement(
            descriptor = descriptor,
            index = index,
            serializer = CheckedSerializer.of(serializer),
            value = value,
        )
    }

    override fun <T : Any> encodeNullableSerializableElement(
        descriptor: SerialDescriptor,
        index: Int,
        serializer: SerializationStrategy<T>,
        value: T?,
    ) {
        encoder.encodeNullableSerializableElement(
            descriptor = descriptor,
            index = index,
            serializer = CheckedSerializer.of(serializer),
            value = value,
        )
    }
}
