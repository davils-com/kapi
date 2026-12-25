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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kapi.runtime.core.codec.Codec
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.codec.JsonTrees
import com.davils.kapi.runtime.core.internal.Utf8
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json

private const val NOT_UTF8: String = "The content is no UTF-8"

internal class JsonCodec(private val json: Json, private val limits: TreeLimits) : Codec {
    override val mediaTypes: List<MediaRange> = listOf(
        MediaRange.Json,
        MediaRange.of("application/*+json"),
        MediaRange.of("text/json"),
    )

    override fun <T> encode(serializer: SerializationStrategy<T>, value: T): ByteString =
        json.encodeToString(serializer, value).encodeToByteString()

    @OptIn(DavilsInternal::class)
    override fun <T> decode(deserializer: DeserializationStrategy<T>, content: ByteString): Decoding<T> {
        val text = Utf8.decodeOrNull(content.toByteArray()) ?: return Decoding.Failed(NOT_UTF8)
        return when (val tree = JsonTrees.parsed(json = json, text = text, limits = limits)) {
            is Decoding.Failed -> {
                tree
            }

            is Decoding.Decoded -> {
                JsonTrees.decode(
                    json = json,
                    deserializer = deserializer,
                    element = tree.value,
                    maxDepth = limits.maxDepth,
                )
            }
        }
    }
}
