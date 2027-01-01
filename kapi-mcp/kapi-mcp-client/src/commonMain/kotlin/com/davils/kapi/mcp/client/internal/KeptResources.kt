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

import com.davils.kapi.mcp.client.ConnectionLimits
import com.davils.kapi.mcp.core.reply.ResourceReply
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.update
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.TimeSource

@OptIn(ExperimentalAtomicApi::class)
internal class KeptResources(
    private val limits: ConnectionLimits,
    private val timeSource: TimeSource.WithComparableMarks,
) {
    private val kept: AtomicReference<Map<String, Kept>> = AtomicReference(emptyMap())

    fun find(uri: String): ResourceReply? {
        val found = kept.load()[uri] ?: return null
        return found.reply.takeIf { found.until.hasNotPassedNow() }
    }

    fun keep(uri: String, reply: ResourceReply, length: Long, timeToLive: Duration) {
        val isTooMuch = limits.maxKeptResources == 0 || length > limits.maxKeptLength
        if (isTooMuch || !timeToLive.isPositive()) return
        val next = Kept(reply = reply, length = length, until = timeSource.markNow() + timeToLive)
        kept.update { known -> besides(next, known - uri) + (uri to next) }
    }

    fun forget(uri: String) {
        kept.update { known -> known - uri }
    }

    fun clear() {
        kept.store(emptyMap())
    }

    private fun besides(next: Kept, others: Map<String, Kept>): Map<String, Kept> {
        var length = next.length
        val newest = others.entries.reversed().take(limits.maxKeptResources - 1)
        val fitting = newest.takeWhile { [_, held] ->
            length += held.length
            length <= limits.maxKeptLength
        }
        return fitting.reversed().associate { [uri, held] -> uri to held }
    }

    private data class Kept(val reply: ResourceReply, val length: Long, val until: ComparableTimeMark)
}
