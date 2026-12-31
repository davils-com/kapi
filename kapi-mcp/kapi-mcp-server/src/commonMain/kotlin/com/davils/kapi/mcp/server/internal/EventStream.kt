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

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update

internal class EventStream(val number: Int, private val maxEvents: Int) {
    private val state = MutableStateFlow(State())

    val position: Int get() = state.value.position

    val isEnded: Boolean get() = state.value.isEnded

    val length: Int get() = state.value.events.sumOf { event -> event.message.text.length }

    val opening: Outgoing = Outgoing(text = "", id = EventIds.of(stream = number, position = 0))

    fun append(message: Message) {
        state.update { before ->
            val position = before.position + 1
            val event = Event(position, Outgoing.of(message, EventIds.of(number, position)))
            State(
                events = (before.events + event).takeLast(maxEvents),
                position = position,
                isEnded = before.isEnded || event.message.isAnswer,
            )
        }
    }

    fun end() {
        state.update { before -> State(before.events, before.position, isEnded = true) }
    }

    fun isKept(position: Int): Boolean {
        val first = state.value.events.firstOrNull()
        val oldest = first?.position ?: (this.position + 1)
        return position in (oldest - 1)..this.position
    }

    fun after(position: Int): Flow<Outgoing> = flow {
        var last = position
        val messages = state.transformWhile { now ->
            now.events.filter { event -> event.position > last }.forEach { event ->
                last = event.position
                emit(event.message)
            }
            !now.isEnded
        }
        emitAll(messages)
    }

    private data class Event(val position: Int, val message: Outgoing)

    private data class State(
        val events: List<Event> = emptyList(),
        val position: Int = 0,
        val isEnded: Boolean = false,
    )
}
