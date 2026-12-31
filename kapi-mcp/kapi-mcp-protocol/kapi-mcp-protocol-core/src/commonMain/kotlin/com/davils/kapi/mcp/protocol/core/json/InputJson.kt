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
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

private const val MODE: String = "mode"

private const val ACCEPT: String = "accept"

/**
 * Writes the questions of an answer and reads what the user said.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object InputJson {
    private val refusals: Map<String?, InputAnswer> =
        mapOf("decline" to InputAnswer.Declined, "cancel" to InputAnswer.Cancelled)

    /**
     * Writes the parameters of a question.
     *
     * @param request the question.
     * @return the parameters of `elicitation/create`.
     * @since 2.3.0
     */
    public fun write(request: InputRequest): JsonObject = buildJsonObject {
        text(name = MODE, value = modeOf(request))
        text(name = Members.MESSAGE, value = request.message)
        when (request) {
            is InputRequest.Form -> put("requestedSchema", request.schema)
            is InputRequest.Link -> text(name = "url", value = request.url)
        }
    }

    /**
     * Returns the capability a client needs to show a question.
     *
     * @param request the question.
     * @return the member of `elicitation` that names it.
     * @since 2.3.0
     */
    public fun modeOf(request: InputRequest): String = when (request) {
        is InputRequest.Form -> "form"
        is InputRequest.Link -> "url"
    }

    /**
     * Reads what the user said.
     *
     * @param value the result of `elicitation/create`, which may come from an attacker.
     * @return the answer, or `null` if [value] is none.
     * @since 2.3.0
     */
    public fun answerOrNull(value: JsonElement): InputAnswer? {
        val members = value as? JsonObject
        val action = members?.get("action")?.textOrNull()
        return refusals[action] ?: members?.takeIf { action == ACCEPT }?.let(::accepted)
    }

    private fun accepted(members: JsonObject): InputAnswer? {
        val content = members[Members.CONTENT] ?: return InputAnswer.Accepted()
        return (content as? JsonObject)?.let(InputAnswer::Accepted)
    }
}
