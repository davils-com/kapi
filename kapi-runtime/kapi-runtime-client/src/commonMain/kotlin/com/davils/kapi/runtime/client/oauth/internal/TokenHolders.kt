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

package com.davils.kapi.runtime.client.oauth.internal

import com.davils.krypt.core.algorithm.DigestAlgorithm
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString

internal class TokenHolders(private val parts: OAuthParts) {
    private val lock: Mutex = Mutex()

    private val kept: LinkedHashMap<ByteString, TokenHolder> = LinkedHashMap()

    suspend fun of(pair: ExchangePair): TokenHolder {
        val digests = parts.settings.crypto.digests
        val key = digests.digest(data = pair.text.encodeToByteString(), algorithm = DigestAlgorithm.Sha256)
        return lock.withLock {
            val holder = kept.remove(key) ?: TokenHolder(parts)
            kept[key] = holder
            if (kept.size > parts.settings.maxSubjects) kept.remove(kept.keys.first())
            holder
        }
    }
}
