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

package com.davils.kapi.runtime.client.internal

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

private const val MOST_SHARES: Int = 4

internal class Inbox<R : Any>(private val capacity: Int, private val mostExtra: Int, private val mostBytes: Long) {
    private val messages: Channel<Held<R>> = Channel(Channel.UNLIMITED)

    private val level: MutableStateFlow<Level> =
        MutableStateFlow(Level(held = 0, bytes = 0L, requests = 0, isDiscarding = false))

    val incoming: Flow<R> = messages.receiveAsFlow().map { taken ->
        level.update { found -> found.changed(messages = -1, bytes = -taken.bytes) }
        taken.message
    }

    val isFull: Boolean get() = !isOpen(level.value)

    suspend fun offer(message: R, bytes: Long): Boolean {
        val found = level.first(::isOpen)
        val isWithin = found.held < capacity + mostExtra && found.bytes / MOST_SHARES < mostBytes
        val isTaken = !found.isDiscarding && isWithin
        if (isTaken) {
            level.update { current -> current.changed(messages = 1, bytes = bytes) }
            messages.trySend(Held(message, bytes))
        }
        return isTaken || found.isDiscarding
    }

    fun awaiting(requests: Int) {
        level.update { found -> found.changed(requests = requests) }
    }

    fun discard() {
        level.update { found -> found.changed(isDiscarding = true) }
    }

    fun close() {
        messages.close()
    }

    private fun isOpen(found: Level): Boolean {
        val isRoomy = found.held < capacity && found.bytes < mostBytes
        return isRoomy || found.requests > 0 || found.isDiscarding
    }

    private data class Held<R : Any>(val message: R, val bytes: Long)

    private class Level(val held: Int, val bytes: Long, val requests: Int, val isDiscarding: Boolean) {
        fun changed(
            messages: Int = 0,
            bytes: Long = 0L,
            requests: Int = this.requests,
            isDiscarding: Boolean = this.isDiscarding,
        ): Level = Level(
            held = held + messages,
            bytes = this.bytes + bytes,
            requests = requests,
            isDiscarding = isDiscarding,
        )
    }
}
