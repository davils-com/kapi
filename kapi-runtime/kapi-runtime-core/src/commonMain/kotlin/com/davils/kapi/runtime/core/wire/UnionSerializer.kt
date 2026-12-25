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

package com.davils.kapi.runtime.core.wire

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.codec.JsonTrees
import com.davils.kapi.runtime.core.codec.internal.UnreadableException
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonContentPolymorphicSerializer
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlin.reflect.KClass

/**
 * Reads and writes a choice between several objects, picked by what the content holds.
 *
 * The object that was picked is read as strictly as any other content of kapi: its numbers and flags must be written as
 * such and lie in the range of their type, and a property marked with [NeverNull] must not be `null`.
 *
 * @param T the type all the objects have in common.
 * @param base the class of [T].
 * @since 2.1.0
 */
public abstract class UnionSerializer<T : Any>(base: KClass<T>) : KSerializer<T> {
    private val polymorphic: KSerializer<T> = object : JsonContentPolymorphicSerializer<T>(base) {
        override fun selectDeserializer(element: JsonElement): DeserializationStrategy<T> = select(element)
    }

    final override val descriptor: SerialDescriptor get() = polymorphic.descriptor

    /**
     * Picks how [element] is read.
     *
     * @param element the content, which may come from an attacker.
     * @return the deserializer of the object that [element] holds.
     * @throws kotlinx.serialization.SerializationException if [element] is none of the choices.
     * @since 2.1.0
     */
    protected abstract fun select(element: JsonElement): DeserializationStrategy<T>

    /**
     * Writes [value] as the object it is.
     *
     * @param encoder the encoder.
     * @param value the value.
     * @since 2.1.0
     */
    final override fun serialize(encoder: Encoder, value: T) {
        polymorphic.serialize(encoder, value)
    }

    /**
     * Reads the object the content holds.
     *
     * @param decoder the decoder, which must be one of JSON.
     * @return the object.
     * @throws kotlinx.serialization.SerializationException if the content is none of the choices or breaks its type.
     * @since 2.1.0
     */
    final override fun deserialize(decoder: Decoder): T {
        val input = decoder as? JsonDecoder ?: return polymorphic.deserialize(decoder)
        val element = input.decodeJsonElement()
        val decoding = JsonTrees.decode(
            json = input.json,
            deserializer = select(element),
            element = element,
            maxDepth = Codecs.HARD_DEPTH,
        )
        return when (decoding) {
            is Decoding.Decoded -> decoding.value
            is Decoding.Failed -> throw UnreadableException(decoding.reason)
        }
    }
}
