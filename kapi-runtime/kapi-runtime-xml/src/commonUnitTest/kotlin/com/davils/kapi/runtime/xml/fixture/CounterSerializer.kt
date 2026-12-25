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

package com.davils.kapi.runtime.xml.fixture

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.encoding.encodeStructure

internal object CounterSerializer : KSerializer<ULong> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Counter") {
        element("count", ULong.serializer().descriptor)
    }

    override fun serialize(encoder: Encoder, value: ULong): Unit = encoder.encodeStructure(descriptor) {
        encodeInlineElement(descriptor, 0).encodeLong(value.toLong())
    }

    override fun deserialize(decoder: Decoder): ULong = decoder.decodeStructure(descriptor) {
        var count = 0uL
        while (decodeElementIndex(descriptor) != CompositeDecoder.DECODE_DONE) {
            val bits = decodeInlineElement(descriptor, 0).decodeLong()
            count = bits.toULong()
        }
        count
    }
}
