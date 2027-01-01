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

import com.davils.kapi.mcp.core.call.Identities
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject

internal class TaskRun(
    val task: Task,
    private val inquiry: Inquiry,
    private val rounds: SealedRounds,
    private val work: ToolWork,
) {
    private val phase: MutableStateFlow<Phase> = MutableStateFlow(Phase.Waited)

    val isHeld: Boolean get() = phase.value == Phase.Held

    fun hold(): Boolean {
        val isHeld = isLeadingTo(Phase.Held)
        if (isHeld) inquiry.quiet()
        return isHeld
    }

    fun isOwnedBy(other: Inquiry): Boolean =
        Identities.of(inquiry.caller.principal) == Identities.of(other.caller.principal)

    suspend fun run(first: Round): Outcome<JsonObject, ProtocolFailure> {
        val outcome = turned(first)
        task.end(outcome)
        return outcome
    }

    private suspend fun turned(round: Round): Outcome<JsonObject, ProtocolFailure> =
        inquiry.context(round).flatMap { context ->
            val outcome = work.call(context)
            val question = Rounds.questionIn(outcome)?.takeIf { rounds.hasRoomAfter(round) }
            question?.let { asked -> asked(round, asked) } ?: work.written(outcome)
        }

    private suspend fun asked(round: Round, question: InputRequired): Outcome<JsonObject, ProtocolFailure>? {
        if (isLeadingTo(Phase.Asking)) return rounds.asking(inquiry = inquiry, round = round, question = question)
        val lacking = Abilities.lackingFor(question, inquiry.capabilities)
        return lacking?.let { found -> Outcome.Failure(Abilities.refusalFor(found)) } ?: resumed(round, question)
    }

    private suspend fun resumed(round: Round, question: InputRequired): Outcome<JsonObject, ProtocolFailure>? =
        answersTo(round, question)?.let { given -> turned(Round.after(round, question, given)) }

    private fun isLeadingTo(next: Phase): Boolean = phase.compareAndSet(expect = Phase.Waited, update = next)

    private suspend fun answersTo(round: Round, question: InputRequired): Map<String, InputAnswer>? {
        val prefix = "${round.number}:"
        val requests = question.requests.associateBy { request: InputRequest -> prefix + request.key }
        val answers = task.ask(requests, rounds.patience)
        return answers?.mapKeys { [key, _] -> key.removePrefix(prefix) }
    }

    private enum class Phase { Waited, Held, Asking }
}
