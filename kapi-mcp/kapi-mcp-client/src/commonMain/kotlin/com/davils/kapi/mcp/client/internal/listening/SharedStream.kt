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

package com.davils.kapi.mcp.client.internal.listening

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.internal.Endurance
import com.davils.kapi.mcp.client.internal.Setback
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class SharedStream(
    private val settings: ConnectionSettings,
    private val listen: suspend (opened: () -> Unit) -> Setback,
) {
    private val scope: CoroutineScope = CoroutineScope(settings.context.minusKey(Job) + SupervisorJob())

    private val phase: MutableStateFlow<Phase> = MutableStateFlow(Phase(0))

    private val turn: Mutex = Mutex()

    private var keeper: Job? = null

    private var holders: Int = 0

    suspend fun hold() {
        val since = begun()
        val _ = begunIn(since)
    }

    suspend fun hear(opened: () -> Unit): Setback {
        val since = begun()
        try {
            val begun = begunIn(since)
            if (begun.isOpen) opened()
            return begun.ending.await()
        } finally {
            withContext(NonCancellable) { release() }
        }
    }

    fun close() {
        scope.cancel()
    }

    private suspend fun begunIn(since: Int): Phase = phase.first { found -> found.generation >= since && found.isBegun }

    private suspend fun begun(): Int = turn.withLock {
        holders += 1
        val last = keeper
        val earlier = last?.takeIf(Job::isActive)
        val since = phase.value.generation.takeIf { earlier != null } ?: (phase.value.generation + 1)
        keeper = earlier ?: scope.launch {
            last?.join()
            keep()
        }
        since
    }

    private suspend fun release() {
        turn.withLock {
            holders -= 1
            if (holders == 0) keeper?.cancel()
        }
    }

    private suspend fun keep() {
        val pauses = Pauses(settings.listening)
        var isLasting = true
        while (isLasting) {
            phase.update { found -> Phase(found.generation + 1) }
            val since = settings.timeSource.markNow()
            val setback = listen { phase.update { found -> found.copy(isBegun = true, isOpen = true) } }
            isLasting = Endurance.isTemporary(setback) && !setback.isSessionLost
            ended(setback, isLasting)
            if (isLasting) delay(pauses.after(since.elapsedNow()))
        }
    }

    private suspend fun ended(setback: Setback, isLasting: Boolean) {
        turn.withLock {
            keeper = keeper.takeIf { isLasting }
            phase.update { found -> found.copy(isBegun = true, isOpen = false) }
            phase.value.ending.complete(setback)
        }
    }

    private data class Phase(
        val generation: Int,
        val isBegun: Boolean = false,
        val isOpen: Boolean = false,
        val ending: CompletableDeferred<Setback> = CompletableDeferred(),
    )
}
