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
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.protocol.core.json.InputJson
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.server.QuestionSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.identity.UuidV4
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.getOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal class OpenRounds(private val settings: QuestionSettings) : Rounds {
    override suspend fun <R : Any> run(
        inquiry: Inquiry,
        call: suspend (CallContext) -> CallOutcome<R>,
    ): Outcome<Turn<R>, ProtocolFailure> = turned(inquiry, Round.FIRST, call)

    private suspend fun <R : Any> turned(
        inquiry: Inquiry,
        round: Round,
        call: suspend (CallContext) -> CallOutcome<R>,
    ): Outcome<Turn<R>, ProtocolFailure> = inquiry.context(round).flatMap { context ->
        val outcome = call(context)
        val next = Rounds.questionIn(outcome)?.let { question -> answered(inquiry, round, question) }
        next?.let { following -> turned(inquiry, following, call) } ?: Outcome.Success(Turn.Ended(outcome))
    }

    private suspend fun answered(inquiry: Inquiry, round: Round, question: InputRequired): Round? {
        val isAsked = round.number < settings.maxRounds
        val isShown = isAsked && Abilities.lackingFor(question, inquiry.capabilities) == null
        if (!isShown) return null
        return answersTo(question, inquiry)?.let { answers -> Round.after(round, question, answers) }
    }

    private suspend fun answersTo(question: InputRequired, inquiry: Inquiry): Map<String, InputAnswer>? {
        val answers = mutableMapOf<String, InputAnswer>()
        question.requests.forEach { request ->
            val isRefused = answers.values.any { answer -> answer !is InputAnswer.Accepted }
            val answer = InputAnswer.Cancelled.takeIf { isRefused } ?: answerTo(request, inquiry)
            answers[request.key] = answer ?: return null
        }
        return answers
    }

    private suspend fun answerTo(request: InputRequest, inquiry: Inquiry): InputAnswer? {
        val said = inquiry.elicit(paramsOf(request), settings.timeout).getOrNull()
        return said?.let(InputJson::answerOrNull)
    }

    private fun paramsOf(request: InputRequest): JsonObject {
        val written = InputJson.write(request)
        if (request !is InputRequest.Link) return written
        return JsonObject(written + ("elicitationId" to JsonPrimitive(UuidV4.random().toString())))
    }
}
