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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kapi.runtime.core.codec.Codec
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.codec.JsonTrees
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json

internal class CborCodec(private val json: Json, private val limits: TreeLimits) : Codec {
    override val mediaTypes: List<MediaRange> = listOf(
        MediaRange.of("application/cbor"),
        MediaRange.of("application/*+cbor"),
    )

    override fun <T> encode(serializer: SerializationStrategy<T>, value: T): ByteString =
        CborWriter().write(json.encodeToJsonElement(serializer, value))

    @OptIn(DavilsInternal::class)
    override fun <T> decode(deserializer: DeserializationStrategy<T>, content: ByteString): Decoding<T> =
        when (val tree = CborReader(content.toByteArray(), limits).read()) {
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
