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

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.client.listening.ServerChange
import com.davils.kapi.mcp.core.ContributionLimits
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndUpdate
import kotlin.concurrent.atomics.update
import kotlin.time.Duration

@OptIn(ExperimentalAtomicApi::class)
internal class Ear(private val kinds: Set<DefinitionKind>, private val resources: Set<String>) {
    val wish: Wish = Wish.of(kinds, resources)

    private val pending: AtomicReference<Pending> = AtomicReference(Pending())

    private val signal: Channel<Unit> = Channel(Channel.CONFLATED)

    fun tell(change: ServerChange) {
        when (change) {
            is ServerChange.Definitions -> if (change.kind in kinds) add(change)
            is ServerChange.Contents -> rootOf(change.uri)?.let { root -> add(shortened(change, root)) }
            is ServerChange.Interrupted, is ServerChange.Ended -> changed { known -> known.cutBy(change) }
            ServerChange.Listening -> Unit
        }
    }

    fun begin(generation: Int) {
        changed { known -> known.begunBy(generation) }
    }

    suspend fun changes(settle: Duration): List<ServerChange> {
        signal.receive()
        delay(settle)
        val taken = pending.fetchAndUpdate { known -> known.copy(changes = emptyList()) }
        return taken.changes
    }

    private fun add(change: ServerChange) {
        changed { known -> known.with(change) { earlier -> rooted(earlier) } }
    }

    private fun changed(step: (Pending) -> Pending) {
        pending.update(step)
        val _ = signal.trySend(Unit)
    }

    private fun shortened(change: ServerChange.Contents, root: String): ServerChange =
        change.takeIf { change.uri.length <= ContributionLimits.MAX_URI_LENGTH } ?: ServerChange.Contents(root)

    private fun rooted(change: ServerChange): ServerChange {
        val root = (change as? ServerChange.Contents)?.let { contents -> rootOf(contents.uri) }
        return root?.let { uri -> ServerChange.Contents(uri) } ?: change
    }

    private fun rootOf(uri: String): String? =
        resources.firstOrNull { resource -> uri == resource || uri.startsWith("$resource/") }
}
