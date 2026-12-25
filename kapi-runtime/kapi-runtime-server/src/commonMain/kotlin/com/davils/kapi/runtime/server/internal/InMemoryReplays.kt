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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.server.webhook.ReplayGuard
import com.davils.kontinuity.cache.Cache
import com.davils.kontinuity.cache.cache
import com.davils.kontinuity.core.Environment
import kotlinx.io.bytestring.ByteString
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

private const val CACHE_NAME: String = "kapi-server-replays"

internal class InMemoryReplays(maxEntries: Int, clock: Clock, environment: Environment) : ReplayGuard {
    private val seen: Cache<ByteString, Instant> = cache(name = CACHE_NAME, environment = environment) {
        maximumSize = maxEntries
        expireAfter { _, until -> (until - clock.now()).coerceAtLeast(Duration.ZERO) }
    }

    override suspend fun isFirstUse(signature: ByteString, until: Instant): Boolean =
        seen.putIfAbsent(signature, until) == null

    override suspend fun release(signature: ByteString) {
        seen.remove(signature)
    }
}
