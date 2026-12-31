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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.TaskTracking
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.json.InputRoundJson
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.InputRound
import com.davils.kapi.mcp.protocol.core.task.TaskJson
import com.davils.kapi.mcp.protocol.core.task.TaskNote
import com.davils.kapi.mcp.protocol.core.task.TaskStatus
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.getOrNull
import com.davils.kore.core.outcome.map
import com.davils.kore.core.outcome.mapFailure
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration

internal class Follower(
    private val settings: ConnectionSettings,
    private val asker: Asker,
    private val answerer: Answerer,
    private val passage: Passage,
) {
    private val tracking: TaskTracking = settings.tasks

    suspend fun follow(created: JsonObject, origin: Origin): Outcome<Answer, RemoteFailure> =
        noteIn(created).flatMap { note -> watched(note.id, Watch(origin)) { Outcome.Success(note) } }

    suspend fun resume(id: String, answers: Map<String, JsonObject>, origin: Origin): Outcome<Answer, RemoteFailure> =
        watched(id, Watch(origin, answers.keys)) { updated(id, answers).flatMap { _ -> found(id) } }

    private suspend fun watched(
        id: String,
        watch: Watch,
        start: suspend () -> Outcome<TaskNote, RemoteFailure>,
    ): Outcome<Answer, RemoteFailure> {
        try {
            val answer = withTimeoutOrNull(tracking.timeout) { answerAfter(start(), watch) }
            return answer ?: Outcome.Failure(RemoteFailure.TimedOut)
        } finally {
            if (!watch.isOver) withContext(NonCancellable) { cancel(id) }
        }
    }

    private suspend fun answerAfter(
        first: Outcome<TaskNote, RemoteFailure>,
        watch: Watch,
    ): Outcome<Answer, RemoteFailure> {
        var step = first
        var answer = answerIn(step, watch)
        while (answer == null) {
            step = step.flatMap { note -> continued(note, watch) }
            answer = answerIn(step, watch)
        }
        return answer
    }

    private fun answerIn(step: Outcome<TaskNote, RemoteFailure>, watch: Watch): Outcome<Answer, RemoteFailure>? =
        when (step) {
            is Outcome.Failure -> {
                step
            }

            is Outcome.Success -> {
                val answer = answerIn(step.value, watch)
                val isWaiting = step.value.status == TaskStatus.InputRequired
                watch.isOver = answer is Outcome.Success || (answer != null && !isWaiting)
                answer
            }
        }

    private fun answerIn(note: TaskNote, watch: Watch): Outcome<Answer, RemoteFailure>? = when (note.status) {
        TaskStatus.Working -> null
        TaskStatus.InputRequired -> openIn(note, watch)?.let { round -> passage.passed(round, note.id) }
        TaskStatus.Completed, TaskStatus.Failed -> endOf(note)
        TaskStatus.Cancelled -> Outcome.Failure(RemoteFailure.Cancelled)
    }

    private fun endOf(note: TaskNote): Outcome<Answer, RemoteFailure> {
        val outcome = TaskJson.outcomeOf(note) ?: return Outcome.Failure(RemoteFailure.Malformed(NO_RESULT))
        return outcome.map { json -> Answer.Done(json, isFirst = false) }.mapFailure(::refusalOf)
    }

    private fun refusalOf(failure: ProtocolFailure): RemoteFailure =
        RemoteFailure.Refused(code = failure.code, message = failure.message, data = failure.data)

    private fun openIn(note: TaskNote, watch: Watch): InputRound? {
        val round = InputRoundJson.read(note.detail).getOrNull() ?: return null
        val open = round.questions.filterKeys { key -> !watch.knows(key) }
        return InputRound(open, state = null).takeIf { open.isNotEmpty() }
    }

    private suspend fun continued(note: TaskNote, watch: Watch): Outcome<TaskNote, RemoteFailure> {
        val open = openIn(note, watch)
        val answered = open?.let { round -> answered(note.id, round, watch) } ?: Outcome.Success(note.detail)
        return answered.flatMap { _ ->
            delay(intervalOf(note))
            found(note.id)
        }
    }

    private suspend fun answered(id: String, round: InputRound, watch: Watch): Outcome<JsonObject, RemoteFailure> {
        watch.ask(round.questions.keys)
        if (watch.rounds > settings.answers.maxRounds) return Outcome.Failure(Dialogue.TOO_OFTEN)
        return answerer.answers(round.questions, watch.origin).flatMap { answers -> updated(id, answers) }
    }

    private fun intervalOf(note: TaskNote): Duration {
        val wanted = note.pollInterval ?: tracking.pollInterval
        return wanted.coerceIn(minimumValue = tracking.minPollInterval, maximumValue = tracking.maxPollInterval)
    }

    private suspend fun found(id: String): Outcome<TaskNote, RemoteFailure> {
        val question = Question(method = MethodNames.GET_TASK, params = paramsOf(id), timeout = settings.timeout)
        return asker.ask(question).flatMap(::noteIn)
    }

    private suspend fun updated(id: String, answers: Map<String, JsonObject>): Outcome<JsonObject, RemoteFailure> {
        val params = InputRoundJson.answering(paramsOf(id), answers, state = null)
        return asker.ask(Question(method = MethodNames.UPDATE_TASK, params = params, timeout = settings.timeout))
    }

    private suspend fun cancel(id: String) {
        val question = Question(
            method = MethodNames.CANCEL_TASK,
            params = paramsOf(id),
            timeout = settings.closeTimeout,
            isRepeatable = false,
        )
        val _ = withTimeoutOrNull(settings.closeTimeout) { asker.ask(question) }
    }

    private companion object {
        private const val NO_RESULT: String = "The task of the server ended without a result"

        private fun paramsOf(id: String): JsonObject = JsonObject(mapOf("taskId" to JsonPrimitive(id)))

        private fun noteIn(json: JsonObject): Outcome<TaskNote, RemoteFailure> =
            TaskJson.read(json).mapFailure(RemoteFailure::Malformed)
    }
}
