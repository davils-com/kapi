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

import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.protocol.core.json.InputRoundJson
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.server.QuestionSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.map
import kotlinx.serialization.json.JsonObject

internal class SealedRounds(private val settings: QuestionSettings) : Rounds {
    private val seal: StateSeal = StateSeal(settings)

    override suspend fun <R : Any> run(
        inquiry: Inquiry,
        call: suspend (CallContext) -> CallOutcome<R>,
    ): Outcome<Turn<R>, ProtocolFailure> = begun(inquiry).flatMap { round ->
        inquiry.context(round).flatMap { context -> turned(inquiry, round, call(context)) }
    }

    private suspend fun begun(inquiry: Inquiry): Outcome<Round, ProtocolFailure> =
        InputRoundJson.stateIn(inquiry.params).flatMap { state ->
            state?.let { text -> resumed(inquiry, text) } ?: Outcome.Success(Round.FIRST)
        }

    private suspend fun resumed(inquiry: Inquiry, state: String): Outcome<Round, ProtocolFailure> {
        val round = seal.opened(state, StateSeal.subjectOf(inquiry)) ?: return Outcome.Failure(FOREIGN)
        return InputRoundJson.answersIn(inquiry.params, round.keys).map { answers -> round.copy(answers = answers) }
    }

    private suspend fun <R : Any> turned(
        inquiry: Inquiry,
        round: Round,
        outcome: CallOutcome<R>,
    ): Outcome<Turn<R>, ProtocolFailure> {
        val question = Rounds.questionIn(outcome)?.takeIf { round.number < settings.maxRounds }
        return question?.let { asked -> asking(inquiry, round, asked) } ?: Outcome.Success(Turn.Ended(outcome))
    }

    private suspend fun asking(
        inquiry: Inquiry,
        round: Round,
        question: InputRequired,
    ): Outcome<Turn<Nothing>, ProtocolFailure> {
        val lacking = Abilities.lackingFor(question, inquiry.capabilities)
        if (lacking != null) return Outcome.Failure(incapable(lacking))
        val state = seal.sealed(Round.after(round, question), StateSeal.subjectOf(inquiry))
        return Outcome.Success(Turn.Asking(InputRoundJson.write(question.requests, state)))
    }

    private fun incapable(lacking: JsonObject): ProtocolFailure = ProtocolFailure(
        code = ErrorCodes.MISSING_CAPABILITY,
        message = "The client cannot ask what the request needs to know",
        data = JsonObject(mapOf("requiredCapabilities" to lacking)),
    )

    private companion object {
        val FOREIGN: ProtocolFailure =
            ProtocolFailure.invalidParams("requestState is none of this request, or it came too late")
    }
}
