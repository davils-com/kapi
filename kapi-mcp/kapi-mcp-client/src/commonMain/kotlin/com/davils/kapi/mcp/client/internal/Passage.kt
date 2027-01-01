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
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.json.InputJson
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.kapi.mcp.protocol.core.request.InputRound
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.getOrElse
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

private const val STATE: String = "state"

private const val TASK: String = "task"

private const val LINKS: String = "links"

internal class Passage(private val settings: ConnectionSettings) {
    private val isOpen: Boolean = settings.answers.isPassingOn

    fun passed(round: InputRound, taskId: String? = null): Outcome<Answer, RemoteFailure>? {
        val isForPerson = round.questions.values.all { question -> question.method == MethodNames.ELICIT }
        if (!isOpen || !isForPerson || round.questions.isEmpty()) return null
        val required = isolated {
            val requests = round.questions.map { [key, question] -> requestOf(key, question) }
            InputRequired(requests, stateOf(round, taskId, requests))
        }
        return required.fold(
            onSuccess = { question -> Outcome.Success(Answer.PassedOn(question)) },
            onFailure = { Outcome.Failure(RemoteFailure.Malformed(UNREADABLE)) },
        )
    }

    fun nested(context: CallContext): CallContext {
        val inner = context.nested()
        if (!isOpen) return inner
        return callContext {
            caller = inner.caller
            depth = inner.depth
            answers = context.answers
            state = context.state
            askable = context.askable
            if (inner.isProgressWanted) onProgress(inner::progress)
        }
    }

    fun resumptionIn(context: CallContext): Resumption? {
        val state = (context.state as? JsonObject)?.takeIf { isOpen } ?: return null
        val links = (state[LINKS] as? JsonArray).orEmpty()
        val given = buildMap {
            context.answers.forEach { [key, answer] ->
                val said = answer as? InputAnswer.Personal ?: return@forEach
                put(key, InputJson.answer(said, isLink = JsonPrimitive(key) in links))
            }
        }
        return Resumption(given, state = Replies.textIn(state, STATE), taskId = Replies.textIn(state, TASK))
    }

    private fun requestOf(key: String, question: InputQuestion): InputRequest.Personal {
        val request = InputJson.read(key, question.params).getOrElse { problem -> error(problem) }
        val message = "${settings.name}: ${request.message}"
        return when (request) {
            is InputRequest.Form -> InputRequest.Form(key = key, message = message, schema = request.schema)
            is InputRequest.Link -> InputRequest.Link(key = key, message = message, url = request.url)
        }
    }

    private fun stateOf(round: InputRound, taskId: String?, requests: List<InputRequest>): JsonObject =
        buildJsonObject {
            val links = requests.filterIsInstance<InputRequest.Link>()
            put(LINKS, JsonArray(links.map { link -> JsonPrimitive(link.key) }))
            round.state?.let { state -> put(STATE, JsonPrimitive(state)) }
            taskId?.let { id -> put(TASK, JsonPrimitive(id)) }
        }

    private companion object {
        private const val UNREADABLE: String = "The server asks something that cannot be shown"
    }
}
