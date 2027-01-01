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

import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

private const val MODE: String = "mode"

private const val ACCEPT: String = "accept"

private const val ACTION: String = "action"

private const val FORM: String = "form"

private const val URL: String = "url"

private const val SCHEMA: String = "requestedSchema"

/**
 * Writes and reads what a server asks a person, and what the person said.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object InputJson {
    private val refusals: Map<String?, InputAnswer.Personal> =
        mapOf("decline" to InputAnswer.Declined, "cancel" to InputAnswer.Cancelled)

    private val schemes: List<String> = listOf("https://", "http://")

    /**
     * Writes the parameters of a question.
     *
     * @param request the question.
     * @return the parameters of `elicitation/create`.
     * @since 2.3.0
     */
    public fun write(request: InputRequest.Personal): JsonObject = buildJsonObject {
        text(name = MODE, value = modeOf(request))
        text(name = Members.MESSAGE, value = request.message)
        when (request) {
            is InputRequest.Form -> put(SCHEMA, request.schema)
            is InputRequest.Link -> text(name = URL, value = request.url)
        }
    }

    /**
     * Reads a question.
     *
     * @param key the key its answer has.
     * @param params the parameters of `elicitation/create`, which may come from an attacker.
     * @return the question, or why it cannot be shown.
     * @since 2.3.0
     */
    public fun read(key: String, params: JsonObject): Outcome<InputRequest.Personal, String> = Reading.of {
        val message = Reading.textIn(params, Members.MESSAGE)
        val mode = Reading.textOrNull(params, MODE) ?: FORM
        require(mode == FORM || mode == URL) { "$MODE must be $FORM or $URL" }
        when (mode == FORM) {
            true -> InputRequest.Form(key = key, message = message, schema = Reading.objectIn(params, SCHEMA))
            false -> InputRequest.Link(key = key, message = message, url = addressIn(params))
        }
    }

    /**
     * Writes what the person said.
     *
     * @param answer the answer.
     * @param isLink whether the question was for a visit, whose answer has no content.
     * @return the result of `elicitation/create`.
     * @since 2.3.0
     */
    public fun answer(answer: InputAnswer.Personal, isLink: Boolean): JsonObject = buildJsonObject {
        when (answer) {
            is InputAnswer.Accepted -> {
                text(name = ACTION, value = ACCEPT)
                if (!isLink) put(Members.CONTENT, answer.content)
            }

            InputAnswer.Declined, InputAnswer.Cancelled -> {
                text(name = ACTION, value = refusals.entries.first { [_, refusal] -> refusal == answer }.key)
            }
        }
    }

    /**
     * Returns the capability a client needs to show a question.
     *
     * @param request the question.
     * @return the member of `elicitation` that names it.
     * @since 2.3.0
     */
    public fun modeOf(request: InputRequest.Personal): String = when (request) {
        is InputRequest.Form -> FORM
        is InputRequest.Link -> URL
    }

    /**
     * Reads what the person said.
     *
     * @param value the result of `elicitation/create`, which may come from an attacker.
     * @return the answer, or `null` if [value] is none.
     * @since 2.3.0
     */
    public fun answerOrNull(value: JsonElement): InputAnswer.Personal? {
        val members = value as? JsonObject
        val action = members?.get(ACTION)?.textOrNull()
        return refusals[action] ?: members?.takeIf { action == ACCEPT }?.let(::accepted)
    }

    private fun addressIn(params: JsonObject): String {
        val address = Reading.textIn(params, URL)
        val rest = schemes.firstOrNull { scheme -> address.startsWith(scheme, ignoreCase = true) }?.let { scheme ->
            address.drop(scheme.length)
        }
        val isAddress = !rest.isNullOrEmpty() && rest.none { char -> char.isWhitespace() || char.isISOControl() }
        require(isAddress) { "$URL must be an address of http or https" }
        return address
    }

    private fun accepted(members: JsonObject): InputAnswer.Personal? {
        val content = members[Members.CONTENT] ?: return InputAnswer.Accepted()
        return (content as? JsonObject)?.let(InputAnswer::Accepted)
    }
}
