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

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject

/**
 * Reads an object whose schema closes it with `additionalProperties: false` and tells it which of the properties it
 * was read from the schema does not know.
 *
 * A `Json` that ignores unknown keys, as the one of the codecs does by default, drops such a property without a
 * trace, and one that does not ignore them refuses it in open objects too. This serializer leaves the decision to the
 * object: the generated model keeps the names and reports each of them when it is validated, so a server refuses the
 * request with the path of the property, while a client may accept an answer of a newer service.
 *
 * Every codec that reads through JSON is covered, among them JSON, CBOR, YAML and forms. Any other format, such as
 * XML, reads and writes the object as [generated] does.
 *
 * @param T the type of the object.
 * @param generated the serializer that reads and writes the properties the schema knows.
 * @param known the names of the properties the schema knows, as they appear in the content.
 * @since 2.1.0
 */
public abstract class ClosedSerializer<T : Any>(
    private val generated: KSerializer<T>,
    private val known: Set<String>,
) : KSerializer<T> {
    final override val descriptor: SerialDescriptor get() = generated.descriptor

    /**
     * Tells [value] the names of the properties it was read from without knowing them.
     *
     * @param value the object that was read.
     * @param names the names, which come from the content and may be hostile; never empty.
     * @since 2.1.0
     */
    protected abstract fun tell(value: T, names: Set<String>)

    /**
     * Writes the properties of [value] the schema knows.
     *
     * @param encoder the encoder.
     * @param value the object.
     * @since 2.1.0
     */
    final override fun serialize(encoder: Encoder, value: T) {
        generated.serialize(encoder, value)
    }

    /**
     * Reads an object and tells it the names it does not know.
     *
     * @param decoder the decoder.
     * @return the object.
     * @since 2.1.0
     */
    final override fun deserialize(decoder: Decoder): T {
        val input = decoder as? JsonDecoder ?: return generated.deserialize(decoder)
        val element = input.decodeJsonElement()
        val value = input.json.decodeFromJsonElement(generated, element)
        val names = (element as? JsonObject)?.keys.orEmpty() - known
        if (names.isNotEmpty()) tell(value, names)
        return value
    }
}
