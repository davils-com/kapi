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

import com.davils.kapi.mcp.core.call.Places
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.ParamsReader
import com.davils.kapi.mcp.protocol.core.task.TaskJson
import com.davils.kapi.mcp.protocol.core.task.TaskNote
import com.davils.kapi.mcp.server.TaskSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.identity.UuidV4
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.map
import com.davils.kore.core.principal.Principal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject

internal class Tasks(
    private val settings: TaskSettings,
    private val rounds: SealedRounds,
    private val scope: CoroutineScope,
) {
    private val places: Places = Places(total = settings.maxTasks, perPrincipal = settings.maxTasksPerPrincipal)

    private val held: MutableStateFlow<Map<String, Held>> = MutableStateFlow(emptyMap())

    val handlers: Map<String, Handler> = mapOf(
        MethodNames.GET_TASK to
            Handler { inquiry -> found(inquiry).map { found -> TaskJson.write(found.run.task.note) } },
        MethodNames.UPDATE_TASK to Handler { inquiry ->
            found(inquiry).flatMap { found ->
                found.run.task
                    .answer(inquiry.params)
                    .map { EMPTY }
            }
        },
        MethodNames.CANCEL_TASK to Handler { inquiry -> found(inquiry).map(::cancelled) },
    )

    suspend fun run(inquiry: Inquiry, work: ToolWork): Outcome<JsonObject, ProtocolFailure> =
        rounds.begun(inquiry).flatMap { round ->
            val task = Task(UuidV4.random().toString(), settings)
            answered(TaskRun(task = task, inquiry = inquiry, rounds = rounds, work = work), inquiry, round)
        }

    fun isFor(inquiry: Inquiry): Boolean = inquiry.isStateless && Abilities.tasksLackingIn(inquiry.capabilities) == null

    fun notesOf(id: String, inquiry: Inquiry): Flow<TaskNote>? {
        val kept = keptFor(inquiry, id) ?: return null
        return kept.run.task.notes
    }

    private suspend fun answered(run: TaskRun, inquiry: Inquiry, round: Round): Outcome<JsonObject, ProtocolFailure> {
        val job = scope.async(inquiry.origin) { run.run(round) }
        try {
            val early = withTimeoutOrNull(settings.after) { job.await() }
            val created = run.task.takeIf { early == null && isHeld(run, inquiry, job) }
            return created?.let { task -> Outcome.Success(TaskJson.created(task.note)) } ?: early ?: job.await()
        } finally {
            if (!run.isHeld) job.cancel()
        }
    }

    private fun isHeld(run: TaskRun, inquiry: Inquiry, job: Job): Boolean {
        val principal = inquiry.caller.principal
        val hasPlace = places.take(principal)
        val isHeld = hasPlace && run.hold()
        when {
            isHeld -> keep(Held(run, job), principal)
            hasPlace -> places.leave(principal)
        }
        return isHeld
    }

    private fun keep(kept: Held, principal: Principal?) {
        val id = kept.run.task.id
        held.update { tasks -> tasks + (id to kept) }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                delay(settings.timeToLive)
            } finally {
                held.update { tasks -> tasks - id }
                places.leave(principal)
                val _ = cancelled(kept)
            }
        }
    }

    private fun found(inquiry: Inquiry): Outcome<Held, ProtocolFailure> {
        val lacking = Abilities.tasksLackingIn(inquiry.capabilities)
        if (lacking != null) return Outcome.Failure(Abilities.refusalFor(lacking))
        return ParamsReader.task(inquiry.params).flatMap { id ->
            keptFor(inquiry, id)?.let { found -> Outcome.Success(found) } ?: Outcome.Failure(UNKNOWN)
        }
    }

    private fun keptFor(inquiry: Inquiry, id: String): Held? =
        held.value[id]?.takeIf { found -> found.run.isOwnedBy(inquiry) }

    private fun cancelled(found: Held): JsonObject {
        found.run.task.cancel()
        found.job.cancel()
        return EMPTY
    }

    private data class Held(val run: TaskRun, val job: Job)

    private companion object {
        val EMPTY: JsonObject = JsonObject(emptyMap())

        val UNKNOWN: ProtocolFailure = ProtocolFailure.invalidParams("There is no such task")
    }
}
