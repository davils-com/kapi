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
import com.davils.kapi.mcp.client.question.AnswerSettings
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.protocol.core.json.InputRoundJson
import com.davils.kapi.mcp.protocol.core.json.ResultTypes
import com.davils.kapi.mcp.protocol.core.request.InputRound
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.mapFailure
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

internal class Dialogue(
    settings: ConnectionSettings,
    private val answerer: Answerer,
    private val follower: Follower,
    private val passage: Passage,
) {
    private val answers: AnswerSettings = settings.answers

    private val turns: Map<String?, suspend (Step, JsonObject) -> Outcome<Answer, RemoteFailure>> = buildMap {
        put(ResultTypes.INPUT_REQUIRED, ::asked)
        if (settings.tasks.isEnabled) put(ResultTypes.TASK) { step, json -> follower.follow(json, step.origin) }
    }

    suspend fun ask(context: CallContext, step: Step): Outcome<Answer, RemoteFailure> {
        val resumption = passage.resumptionIn(context) ?: return turned(step)
        val task = resumption.taskId?.let { id -> follower.resume(id, resumption.answers, step.origin) }
        return task ?: turned(answering(step, resumption.answers, resumption.state))
    }

    private suspend fun turned(step: Step): Outcome<Answer, RemoteFailure> =
        when (val sent = step.send(step.question)) {
            is Outcome.Failure -> visited(step, sent)
            is Outcome.Success -> heard(step, sent.value)
        }

    private suspend fun heard(step: Step, json: JsonObject): Outcome<Answer, RemoteFailure> {
        val turn = turns[Replies.textIn(json, ResultTypes.MEMBER)]
        return turn?.invoke(step, json) ?: Outcome.Success(Answer.Done(json, isFirst = step.number == 1))
    }

    private suspend fun asked(step: Step, json: JsonObject): Outcome<Answer, RemoteFailure> {
        val read = InputRoundJson.read(json).mapFailure(RemoteFailure::Malformed)
        return read.flatMap { round -> passage.passed(round) ?: answered(step, round) }
    }

    private suspend fun answered(step: Step, round: InputRound): Outcome<Answer, RemoteFailure> {
        if (step.number > answers.maxRounds) return Outcome.Failure(TOO_OFTEN)
        return answerer.answers(round.questions, step.origin).flatMap { given ->
            if (given.isEmpty()) delay(pause * step.number)
            turned(answering(step, given, round.state))
        }
    }

    private suspend fun visited(step: Step, refused: Outcome.Failure<RemoteFailure>): Outcome<Answer, RemoteFailure> {
        val links = Links.wantedIn(refused.failure)
        if (links.isEmpty() || answers.links == null || step.number > answers.maxRounds) return refused
        return answerer.answers(links, step.origin).flatMap { given ->
            when (Links.areVisited(given)) {
                true -> turned(step.next(step.question.params))
                false -> refused
            }
        }
    }

    private fun answering(step: Step, given: Map<String, JsonObject>, state: String?): Step =
        step.next(InputRoundJson.answering(step.question.params, given, state))

    companion object {
        val TOO_OFTEN: RemoteFailure = RemoteFailure.Malformed("The server asks too often")

        private val pause: Duration = 100.milliseconds
    }
}
