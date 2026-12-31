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

import com.davils.kapi.mcp.client.listening.ServerChange

private const val MOST: Int = 256

internal data class Pending(val generation: Int? = null, val changes: List<ServerChange> = emptyList())

internal fun Pending.begunBy(next: Int): Pending {
    if (generation == next) return this
    return Pending(next, changes.filterIsInstance<ServerChange.Interrupted>() + ServerChange.Listening)
}

internal fun Pending.cutBy(change: ServerChange): Pending =
    Pending(changes = changes.filterNot { earlier -> earlier is ServerChange.Interrupted } + change)

internal fun Pending.with(change: ServerChange, rooted: (ServerChange) -> ServerChange): Pending {
    if (generation == null) return this
    val all = changes - change + change
    return copy(changes = all.takeIf { all.size <= MOST } ?: all.map(rooted).distinct())
}
