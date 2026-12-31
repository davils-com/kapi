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
import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.client.internal.Endurance
import com.davils.kapi.mcp.client.internal.Host
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.client.listening.ListeningSettings
import com.davils.kapi.mcp.client.listening.ServerChange
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration

internal class Hub(
    private val connection: ConnectionSettings,
    private val host: Host,
    private val events: Emitter<ConnectionEvent>,
    private val listener: Listener,
    private val expire: () -> Unit,
) {
    private val settings: ListeningSettings = connection.listening

    private val scope: CoroutineScope = CoroutineScope(connection.context.minusKey(Job) + SupervisorJob())

    private val audience: MutableStateFlow<Audience> = MutableStateFlow(Audience())

    private val wishes: Flow<Wish> = audience.map { known -> known.wish }.distinctUntilChanged()

    private val turn: Mutex = Mutex()

    private var keeper: Job? = null

    fun changes(kinds: Set<DefinitionKind>, resources: Set<String>): Flow<List<ServerChange>> = flow {
        val ear = Ear(kinds, resources)
        try {
            join(ear)
            var isOver = false
            while (!isOver) {
                val changes = ear.changes(settings.settle)
                if (changes.isNotEmpty()) emit(changes)
                isOver = changes.any { change -> change is ServerChange.Ended }
            }
        } finally {
            withContext(NonCancellable) { leave(ear) }
        }
    }

    fun updatesOf(uri: String): Flow<Unit> = changes(emptySet(), setOf(uri)).mapNotNull { changes ->
        Unit.takeIf { changes.any { change -> change is ServerChange.Contents || change is ServerChange.Listening } }
    }

    fun tell(change: ServerChange) {
        audience.value.ears.forEach { ear -> ear.tell(change) }
    }

    fun close() {
        scope.cancel()
        tell(ServerChange.Ended(RemoteFailure.Closed))
    }

    private suspend fun join(ear: Ear) {
        if (!hasRoomFor(ear.wish)) {
            ear.tell(ServerChange.Ended(RemoteFailure.Unsupported))
            return
        }
        val joined = turn.withLock {
            val joined = audience.updateAndGet { known -> known.copy(ears = known.ears + ear) }
            val earlier = keeper
            if (earlier?.isActive != true) {
                keeper = scope.launch {
                    earlier?.join()
                    keep()
                }
            }
            joined
        }
        greet(ear, joined)
        if (host.isClosed) ear.tell(ServerChange.Ended(RemoteFailure.Closed))
    }

    private suspend fun leave(ear: Ear) {
        turn.withLock {
            val left = audience.updateAndGet { known -> known.copy(ears = known.ears - ear) }
            if (left.ears.isEmpty()) {
                keeper?.cancel()
                val _ = begun()
            }
        }
    }

    private fun hasRoomFor(wish: Wish): Boolean {
        val resources = audience.value.wish.resources + wish.resources
        return settings.isEnabled && !wish.isEmpty && resources.size <= settings.maxResources
    }

    private suspend fun keep() {
        val pauses = Pauses(settings)
        var setback = heard(begun())
        while (setback == null || Endurance.isTemporary(setback)) {
            val since = audience.value.since
            val lived = since?.elapsedNow() ?: Duration.ZERO
            val generation = begun()
            setback?.let { found -> interrupted(found.failure, pauses.after(lived)) }
            setback = heard(generation)
        }
        ended(setback.failure)
    }

    private fun begun(): Int {
        val known = audience.updateAndGet { known -> Audience(known.generation + 1, known.ears) }
        return known.generation
    }

    private suspend fun heard(generation: Int): Setback? = when (val open = host.opened()) {
        is Outcome.Failure -> open.failure
        is Outcome.Success -> listener.listen(open.value, wishes) { asked, granted -> hear(generation, asked, granted) }
    }

    private fun hear(generation: Int, asked: Wish, granted: Wish) {
        val earlier = audience.value.heard
        if (earlier == null) expire()
        val heard = Heard(asked = asked, granted = granted)
        val now = connection.timeSource.markNow()
        val known = audience.updateAndGet { found -> found.hearing(generation = generation, heard = heard, now = now) }
        known.ears.forEach { ear -> greet(ear, known) }
        if (earlier == null) events.emit { ConnectionEvent.Listening(connection.name) }
    }

    private fun greet(ear: Ear, known: Audience) {
        val heard = known.heard?.takeIf { found -> ear.wish in found.asked } ?: return
        when ((heard.granted within ear.wish).isEmpty) {
            true -> ear.tell(ServerChange.Ended(RemoteFailure.Unsupported))
            false -> ear.begin(known.generation)
        }
    }

    private suspend fun interrupted(failure: RemoteFailure, pause: Duration) {
        report(failure)
        tell(ServerChange.Interrupted(failure))
        delay(pause)
    }

    private suspend fun ended(failure: RemoteFailure) {
        report(failure)
        turn.withLock {
            tell(ServerChange.Ended(failure))
            audience.update { known -> Audience(known.generation) }
            keeper = null
        }
    }

    private fun report(failure: RemoteFailure) {
        if (!host.isClosed) events.emit { ConnectionEvent.ListeningFailed(connection.name, failure) }
    }
}
