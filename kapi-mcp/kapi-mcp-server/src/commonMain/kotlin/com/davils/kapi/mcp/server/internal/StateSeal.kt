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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.call.Identities
import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kapi.mcp.protocol.core.json.CanonicalJson
import com.davils.kapi.mcp.protocol.core.json.InputRoundJson
import com.davils.kapi.mcp.server.QuestionSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.krypt.core.algorithm.AeadAlgorithm
import com.davils.krypt.primitive.Crypto
import com.davils.krypt.primitive.cipher.SealedBox
import com.davils.krypt.primitive.key.SecretKey
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.io.encoding.Base64

private const val PURPOSE: String = "kapi.mcp.state.1"

internal class StateSeal(private val settings: QuestionSettings, private val crypto: Crypto = Crypto()) {
    private val keys: List<SecretKey> = settings.keys.ifEmpty { listOf(crypto.keys.generateSecret()) }

    suspend fun sealed(round: Round, subject: ByteString): String {
        val expiry = settings.clock.now() + settings.timeout
        val envelope = Envelope(
            expiry = expiry.toEpochMilliseconds(),
            number = round.number,
            kinds = round.kinds,
            state = round.state,
        )
        val box = crypto.aead.seal(
            key = keys.first(),
            plaintext = Json.encodeToString(envelope).encodeToByteString(),
            associatedData = subject,
            algorithm = ALGORITHM,
        )
        return encoding.encode(box.encoded.toByteArray())
    }

    suspend fun opened(text: String, subject: ByteString): Round? {
        val encoded = isolated { ByteString(encoding.decode(text)) }.getOrNull() ?: return null
        val content = SealedBox.decodeOrNull(encoded, ALGORITHM)?.let { box -> contentOf(box, subject) }
        val envelope = content?.let { found -> Json.decodeFromString<Envelope>(found.decodeToString()) }
        return envelope?.takeIf { found -> found.expiry > settings.clock.now().toEpochMilliseconds() }?.toRound()
    }

    private suspend fun contentOf(box: SealedBox, subject: ByteString): ByteString? = keys.firstNotNullOfOrNull { key ->
        crypto.aead.open(key = key, box = box, associatedData = subject, algorithm = ALGORITHM)
    }

    @Serializable
    private data class Envelope(
        val expiry: Long,
        val number: Int,
        val kinds: Map<String, InputKind>,
        val state: JsonElement?,
    ) {
        fun toRound(): Round = Round(number, kinds, state)
    }

    companion object {
        const val KEY_BITS: Int = 256

        private val ALGORITHM: AeadAlgorithm = AeadAlgorithm.Aes256Gcm

        private val encoding: Base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

        fun subjectOf(inquiry: Inquiry): ByteString {
            val caller = Identities.of(inquiry.caller.principal).map { link -> JsonArray(link.map(::JsonPrimitive)) }
            val subject = JsonArray(
                listOf(
                    JsonPrimitive(PURPOSE),
                    JsonPrimitive(inquiry.method),
                    JsonArray(caller),
                    InputRoundJson.subjectOf(inquiry.params),
                ),
            )
            return CanonicalJson.write(subject).encodeToByteString()
        }
    }
}
