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

package com.davils.kapi.mcp.client.internal

import com.davils.krypt.core.algorithm.DigestAlgorithm
import com.davils.krypt.primitive.Crypto
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.io.encoding.Base64

internal class Fingerprints(private val crypto: Crypto = Crypto()) {
    suspend fun of(definition: JsonObject, ignored: Set<String>): String {
        val text = ordered(JsonObject(definition - ignored)).toString()
        val digest = crypto.digests.digest(data = text.encodeToByteString(), algorithm = DigestAlgorithm.Sha256)
        return "sha256-" + Base64.encode(digest.toByteArray())
    }

    private fun ordered(value: JsonElement): JsonElement = when (value) {
        is JsonObject -> JsonObject(value.keys.sorted().associateWith { name -> ordered(value.getValue(name)) })
        is JsonArray -> JsonArray(value.map(::ordered))
        is JsonPrimitive -> value
    }
}
