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

package com.davils.kapi.runtime.core.wire

import com.davils.kapi.runtime.core.codec.internal.Members
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

private const val REPEATED: String = "A map repeats a key"

/**
 * Writes and reads a map as the serializer of kotlinx.serialization does, but reads it into a map that finds a key by
 * its order once it is large, never by its hash code.
 *
 * The hash maps of Kotlin/Native and WebAssembly take time that grows with the square of the number of keys when a
 * sender chooses keys with the same hash code. Generated models read every map with this serializer; a model of the
 * application does so with `@Serializable(with = OrderedMapSerializer::class)` on the type of the property. The map is
 * read-only and keeps the order of the content. The serializer is immutable and safe to share between threads.
 *
 * @param K the type of the keys.
 * @param V the type of the values.
 * @param keys the serializer of the keys.
 * @param values the serializer of the values.
 * @since 2.1.0
 */
public class OrderedMapSerializer<K : Comparable<K>, V>(
    private val keys: KSerializer<K>,
    private val values: KSerializer<V>,
) : KSerializer<Map<K, V>> {
    private val plain: KSerializer<Map<K, V>> = MapSerializer(keys, values)

    override val descriptor: SerialDescriptor = plain.descriptor

    /**
     * Writes [value] as an object.
     *
     * @param encoder the encoder.
     * @param value the map.
     * @since 2.1.0
     */
    override fun serialize(encoder: Encoder, value: Map<K, V>): Unit = plain.serialize(encoder, value)

    /**
     * Reads an object as a map.
     *
     * @param decoder the decoder, whose content may come from an attacker.
     * @return the map, in the order of the content.
     * @throws SerializationException if the content is no object of such keys and values or repeats a key.
     * @since 2.1.0
     */
    override fun deserialize(decoder: Decoder): Map<K, V> {
        val composite = decoder.beginStructure(descriptor)
        val members = Members<K, V>()
        var index = composite.decodeElementIndex(descriptor)
        while (index != CompositeDecoder.DECODE_DONE) {
            val key = composite.decodeSerializableElement(descriptor, index, keys)
            val next = composite.decodeElementIndex(descriptor)
            val isNew = members.add(key, composite.decodeSerializableElement(descriptor, next, values))
            if (!isNew) throw SerializationException(REPEATED)
            index = composite.decodeElementIndex(descriptor)
        }
        composite.endStructure(descriptor)
        return members.build()
    }
}
