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

import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.protocol.core.json.InputRoundJson
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.task.TaskJson
import com.davils.kapi.mcp.protocol.core.task.TaskNote
import com.davils.kapi.mcp.protocol.core.task.TaskStatus
import com.davils.kapi.mcp.server.TaskSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.map
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Instant

internal class Task(val id: String, private val settings: TaskSettings) {
    private val createdAt: Instant = settings.clock.now()

    private val states: MutableStateFlow<TaskState> = MutableStateFlow(TaskState(TaskStatus.Working, createdAt))

    val note: TaskNote get() = noteOf(states.value)

    val notes: Flow<TaskNote> = states.transformWhile { state ->
        emit(noteOf(state))
        !state.status.isFinal
    }

    suspend fun ask(requests: Map<String, InputRequest>, patience: Duration): Map<String, InputAnswer>? {
        change { state ->
            state.copy(status = TaskStatus.InputRequired, detail = TaskJson.asking(requests), open = requests)
        }
        val answered = withTimeoutOrNull(patience) { states.first { state -> state.open.isEmpty() } }
        change { state -> TaskState(TaskStatus.Working, state.updatedAt) }
        return answered?.answers
    }

    fun answer(params: JsonObject): Outcome<Unit, ProtocolFailure> =
        InputRoundJson.answersIn(params, states.value.open.mapValues { [_, request] -> request.kind }).map { given ->
            change { state -> after(state, given) }
        }

    fun end(outcome: Outcome<JsonObject, ProtocolFailure>) {
        val status = TaskStatus.Completed.takeIf { outcome is Outcome.Success } ?: TaskStatus.Failed
        change { state -> TaskState(status, state.updatedAt, TaskJson.ended(outcome)) }
    }

    fun cancel() {
        change { state -> TaskState(TaskStatus.Cancelled, state.updatedAt) }
    }

    private fun after(state: TaskState, given: Map<String, InputAnswer>): TaskState {
        val open = state.open - given.keys
        val answers = state.answers + given.filterKeys(state.open::containsKey)
        if (open.isEmpty()) {
            return TaskState(
                status = TaskStatus.Working,
                updatedAt = state.updatedAt,
                answers = answers,
            )
        }
        return state.copy(detail = TaskJson.asking(open), open = open, answers = answers)
    }

    private fun change(next: (TaskState) -> TaskState) {
        states.update { state ->
            val changed = state.takeIf { found -> found.status.isFinal } ?: next(state)
            changed.takeIf { found -> found == state } ?: changed.copy(updatedAt = settings.clock.now())
        }
    }

    private fun noteOf(state: TaskState): TaskNote = TaskNote(
        id = id,
        status = state.status,
        createdAt = createdAt,
        updatedAt = state.updatedAt,
        timeToLive = settings.timeToLive,
        pollInterval = settings.pollInterval,
        detail = state.detail,
    )
}
