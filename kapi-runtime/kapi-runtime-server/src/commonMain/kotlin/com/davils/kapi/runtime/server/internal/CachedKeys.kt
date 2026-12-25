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

import com.davils.kapi.runtime.server.security.KeySource
import com.davils.kontinuity.cache.Cache
import com.davils.kontinuity.cache.cache
import com.davils.kontinuity.core.Environment
import com.davils.kore.core.failure.attempted
import com.davils.krypt.jose.JoseKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val CACHE_NAME: String = "kapi-server-keys"

private val STALE: Duration = 1.hours

private val SHORTEST_INTERVAL: Duration = 30.seconds

internal class CachedKeys(
    private val source: KeySource,
    lifetime: Duration,
    environment: Environment,
) : KeySource {
    private val clock: TimeSource.WithComparableMarks = environment.timeSource

    private val cached: Cache<Unit, List<JoseKey>> = cache(name = CACHE_NAME, environment = environment) {
        maximumSize = 1
        expireAfterWrite = lifetime
        staleOnFailure = STALE
    }

    private val reloading: Mutex = Mutex()

    private var reloaded: ComparableTimeMark? = null

    override suspend fun keys(): List<JoseKey> = cached.getOrLoad(Unit) { source.keys() }

    override suspend fun keysFor(keyId: String): List<JoseKey> {
        val known = keys()
        if (known.isKnown(keyId)) return known
        return reloading.withLock { reload(keyId) }
    }

    private suspend fun reload(keyId: String): List<JoseKey> {
        val known = keys()
        val isRecent = reloaded?.let { mark -> mark.elapsedNow() < SHORTEST_INTERVAL } == true
        if (isRecent || known.isKnown(keyId)) return known
        reloaded = clock.markNow()
        val fresh = attempted { source.keys() }.getOrNull()
        fresh?.let { keys -> cached.put(Unit, keys) }
        return fresh ?: known
    }

    private fun List<JoseKey>.isKnown(keyId: String): Boolean = any { key -> key.keyId == keyId }
}
