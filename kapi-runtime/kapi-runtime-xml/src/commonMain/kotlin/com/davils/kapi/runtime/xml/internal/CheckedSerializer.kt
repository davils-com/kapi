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
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Encoder

internal class CheckedSerializer<T>(private val serializer: SerializationStrategy<T>) : SerializationStrategy<T> {
    override val descriptor: SerialDescriptor get() = serializer.descriptor

    override fun serialize(encoder: Encoder, value: T) {
        serializer.serialize(CheckedEncoder(encoder), value)
    }

    companion object {
        @OptIn(ExperimentalSerializationApi::class)
        fun <T> of(serializer: SerializationStrategy<T>): SerializationStrategy<T> {
            val isPolymorphic = serializer.descriptor.kind is PolymorphicKind
            return serializer.takeIf { isPolymorphic } ?: CheckedSerializer(serializer)
        }
    }
}
