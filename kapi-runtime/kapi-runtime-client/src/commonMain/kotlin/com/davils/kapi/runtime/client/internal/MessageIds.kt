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

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.channel.Correlation
import com.davils.kapi.runtime.core.codec.Codec
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kore.core.failure.isolated
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.json.JsonElement

internal class MessageIds<S, R : Any>(private val correlation: Correlation<S, R>?, private val codec: Codec) {
    private val sentOf: (S) -> String? = correlation?.sent ?: { null }

    private val receivedOf: (R) -> String? = correlation?.received ?: { null }

    fun sent(message: S, bytes: ByteString?): String? {
        val json = correlation?.json
        if (json != null) return bytes?.let { encoded -> jsonId(encoded, json.sent) }
        return isolated { sentOf(message) }.getOrNull()
    }

    fun received(message: R, bytes: ByteString): String? {
        val json = correlation?.json
        if (json != null) return jsonId(bytes, json.received)
        return isolated { receivedOf(message) }.getOrNull()
    }

    private fun jsonId(bytes: ByteString, id: (JsonElement) -> String?): String? {
        val element = elementOf(bytes) ?: return null
        return isolated { id(element) }.getOrNull()
    }

    private fun elementOf(bytes: ByteString): JsonElement? {
        val decoding = isolated { codec.decode(JsonElement.serializer(), bytes) }.getOrNull()
        return (decoding as? Decoding.Decoded)?.value
    }
}
