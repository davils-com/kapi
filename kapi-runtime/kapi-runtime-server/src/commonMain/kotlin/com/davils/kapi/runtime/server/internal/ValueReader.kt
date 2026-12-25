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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.codec.JsonTrees
import com.davils.kapi.runtime.core.codec.multipart.MultipartPart
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.server.request.ParameterType
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

private const val UNDECLARED: String = "The part has a media type the operation does not read"

internal class ValueReader(private val codecs: Codecs) {
    fun <T : Any> parameter(type: ParameterType<T>, text: String): T? {
        val literal = JsonPrimitive(text).takeIf { type.isQuoted } ?: literalOf(text) ?: return null
        val decoding = JsonTrees.decode(
            json = codecs.json,
            deserializer = type.deserializer,
            element = literal,
            maxDepth = codecs.maxDepth,
        )
        return valueOf(decoding)
    }

    fun <T : Any> fields(deserializer: DeserializationStrategy<T>, element: JsonElement): T? =
        valueOf(JsonTrees.decodeTexts(codecs.json, deserializer, element))

    fun <T : Any> part(
        part: MultipartPart,
        deserializer: DeserializationStrategy<T>,
        mediaTypes: List<MediaType>,
    ): Decoding<T> {
        require(mediaTypes.isNotEmpty()) { "A part is read as at least one media type" }
        val type = part.contentType ?: mediaTypes.first()
        val isDeclared = mediaTypes.any { declared -> MediaRange.of(declared).matches(type) }
        if (!isDeclared) return Decoding.Failed(UNDECLARED)
        return codecs.decode(deserializer, part.content, type)
    }

    private fun literalOf(text: String): JsonPrimitive? = valueOf(JsonTrees.read(codecs, text)) as? JsonPrimitive

    private fun <T : Any> valueOf(decoding: Decoding<T>): T? = (decoding as? Decoding.Decoded)?.value
}
