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
internal class CheckedEncoder(private val encoder: Encoder) : Encoder by encoder {
    override fun encodeFloat(value: Float) {
        encoder.encodeFloat(XmlNumbers.finite(value))
    }

    override fun encodeDouble(value: Double) {
        encoder.encodeDouble(XmlNumbers.finite(value))
    }

    override fun encodeInline(descriptor: SerialDescriptor): Encoder = of(descriptor, encoder.encodeInline(descriptor))

    override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder =
        CheckedStructureEncoder(encoder.beginStructure(descriptor))

    override fun beginCollection(descriptor: SerialDescriptor, collectionSize: Int): CompositeEncoder =
        CheckedStructureEncoder(encoder.beginCollection(descriptor, collectionSize))

    override fun <T> encodeSerializableValue(serializer: SerializationStrategy<T>, value: T) {
        encoder.encodeSerializableValue(CheckedSerializer.of(serializer), value)
    }

    override fun <T : Any> encodeNullableSerializableValue(serializer: SerializationStrategy<T>, value: T?) {
        encoder.encodeNullableSerializableValue(CheckedSerializer.of(serializer), value)
    }

    companion object {
        fun of(descriptor: SerialDescriptor, encoder: Encoder): Encoder {
            if (XmlNumbers.isUnsigned(descriptor)) return UnsignedEncoder(encoder)
            return CheckedEncoder(encoder)
        }
    }
}
