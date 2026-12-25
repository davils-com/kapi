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

import com.davils.kore.core.failure.isolated
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.AbstractEncoder
import kotlinx.serialization.modules.SerializersModule

@OptIn(ExperimentalSerializationApi::class)
internal class FiniteEncoder private constructor(override val serializersModule: SerializersModule) :
    AbstractEncoder() {
    private var isFinite: Boolean = true

    override fun encodeValue(value: Any): Unit = Unit

    override fun encodeNull(): Unit = Unit

    override fun encodeEnum(enumDescriptor: SerialDescriptor, index: Int): Unit = Unit

    override fun encodeFloat(value: Float) {
        isFinite = isFinite && value.isFinite()
    }

    override fun encodeDouble(value: Double) {
        isFinite = isFinite && value.isFinite()
    }

    companion object {
        fun <T> isFinite(serializer: SerializationStrategy<T>, value: T, module: SerializersModule): Boolean {
            val encoder = FiniteEncoder(module)
            isolated { serializer.serialize(encoder, value) }
            return encoder.isFinite
        }
    }
}
