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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kapi.mcp.protocol.core.internal.Rpc
import com.davils.kapi.mcp.protocol.core.internal.Rule
import com.davils.kapi.mcp.protocol.core.internal.filled
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.kapi.mcp.protocol.core.request.InputRound
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

private const val REQUESTS: String = "inputRequests"

private const val RESPONSES: String = "inputResponses"

private const val STATE: String = "requestState"

/**
 * Writes and reads how a request is answered with questions and repeated with their answers.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object InputRoundJson {
    private val rules: List<Rule> = listOf(
        Rule.member(name = STATE, message = "must be a string") { value -> value.textOrNull() != null },
        Rule.member(name = RESPONSES, message = "must be an object") { value -> value is JsonObject },
    )

    /**
     * Writes the result that asks for input.
     *
     * @param requests the questions.
     * @param state what the client hands back with the answers.
     * @return the result.
     * @since 2.3.0
     */
    public fun write(requests: List<InputRequest>, state: String): JsonObject = buildJsonObject {
        text(name = ResultTypes.MEMBER, value = ResultTypes.INPUT_REQUIRED)
        requests(requests.associateBy(InputRequest::key)).forEach { [name, value] -> put(name, value) }
        text(name = STATE, value = state)
    }

    /**
     * Writes the questions of something that goes on once they are answered.
     *
     * @param requests the questions by the keys their answers have.
     * @return the member that holds them.
     * @since 2.3.0
     */
    public fun requests(requests: Map<String, InputRequest>): JsonObject =
        JsonObject(mapOf(REQUESTS to JsonObject(requests.mapValues { [_, request] -> questionOf(request) })))

    /**
     * Reads the result that asks for input.
     *
     * @param json the result, which may come from an attacker.
     * @return what the server needs, or why the result does not say it.
     * @since 2.3.0
     */
    public fun read(json: JsonObject): Outcome<InputRound, String> = Reading.of {
        val asked = json[REQUESTS]?.let { value -> Reading.objectOf(value, REQUESTS) }.orEmpty()
        val state = json[STATE]?.let { value -> requireNotNull(value.textOrNull()) { "$STATE must be a string" } }
        require(asked.isNotEmpty() || state != null) { "$REQUESTS or $STATE is missing" }
        require(asked.size <= ContributionLimits.MAX_QUESTIONS) {
            "$REQUESTS has more than ${ContributionLimits.MAX_QUESTIONS} entries"
        }
        InputRound(asked.mapValues { [_, question] -> questionIn(question) }, state)
    }

    /**
     * Writes the parameters of a request that is repeated with answers.
     *
     * @param params the parameters of the request, with or without the answers of an earlier round.
     * @param answers the answers by the keys of their questions.
     * @param state what the server wanted back, or `null`.
     * @return the parameters.
     * @since 2.3.0
     */
    public fun answering(params: JsonObject, answers: Map<String, JsonObject>, state: String?): JsonObject =
        buildJsonObject {
            val kept = params - setOf(STATE, RESPONSES)
            kept.forEach { [name, value] -> put(name, value) }
            filled(RESPONSES, JsonObject(answers))
            text(name = STATE, value = state)
        }

    /**
     * Reads the state a client hands back.
     *
     * @param params the parameters of the request, which may come from an attacker.
     * @return the state, `null` if there is none, or what is wrong.
     * @since 2.3.0
     */
    public fun stateIn(params: JsonObject): Outcome<String?, ProtocolFailure> {
        val problem = Rule.problemOf(rules, params) ?: return Outcome.Success(params[STATE]?.textOrNull())
        return Outcome.Failure(ProtocolFailure.invalidParams(problem))
    }

    /**
     * Reads the answers a client hands back.
     *
     * @param params the parameters of the request, which may come from an attacker.
     * @param kinds what was asked for, by the keys of the questions; an answer to any other is passed over.
     * @return the answers by the keys of their questions, or what is wrong.
     * @since 2.3.0
     */
    public fun answersIn(
        params: JsonObject,
        kinds: Map<String, InputKind>,
    ): Outcome<Map<String, InputAnswer>, ProtocolFailure> {
        val given = (params[RESPONSES] as? JsonObject).orEmpty().filterKeys(kinds::containsKey)
        val answers = buildMap {
            given.forEach { [key, value] ->
                QuestionJson.answerOrNull(value, kinds.getValue(key))?.let { found -> put(key, found) }
            }
        }
        if (answers.size == given.size) return Outcome.Success(answers)
        return Outcome.Failure(ProtocolFailure.invalidParams("$RESPONSES has an answer that is none"))
    }

    /**
     * Leaves out what belongs to a repetition, so that a request and its repetitions are the same.
     *
     * @param params the parameters of a request.
     * @return the parameters that say what is asked for.
     * @since 2.3.0
     */
    public fun subjectOf(params: JsonObject): JsonObject = JsonObject(params - setOf(STATE, RESPONSES, Members.META))

    private fun questionIn(value: JsonElement): InputQuestion {
        val members = Reading.objectOf(value, REQUESTS)
        val params = members[Rpc.PARAMS] as? JsonObject ?: Reading.EMPTY
        return InputQuestion(Reading.textIn(members, Rpc.METHOD), params)
    }

    private fun questionOf(request: InputRequest): JsonElement = buildJsonObject {
        val question = QuestionJson.write(request)
        text(name = Rpc.METHOD, value = question.method)
        put(Rpc.PARAMS, question.params)
    }
}
