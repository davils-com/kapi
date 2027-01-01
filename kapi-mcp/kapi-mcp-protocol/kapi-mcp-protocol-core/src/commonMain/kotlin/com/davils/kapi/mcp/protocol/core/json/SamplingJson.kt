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

import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.protocol.core.internal.ContentReader
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kapi.mcp.protocol.core.internal.filled
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.getOrElse
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull

private const val MESSAGES: String = "messages"

private const val MAX_TOKENS: String = "maxTokens"

private const val SYSTEM_PROMPT: String = "systemPrompt"

private const val TEMPERATURE: String = "temperature"

private const val STOP_SEQUENCES: String = "stopSequences"

private const val PREFERENCES: String = "modelPreferences"

private const val MODEL: String = "model"

private const val STOP_REASON: String = "stopReason"

/**
 * Writes and reads what a server asks the model of a client, and what the model said.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object SamplingJson {
    /**
     * Writes the parameters of a question.
     *
     * @param request the question.
     * @return the parameters of `sampling/createMessage`.
     * @since 2.3.0
     */
    public fun write(request: InputRequest.Sampling): JsonObject = buildJsonObject {
        put(MESSAGES, ReplyJson.prompt(PromptResult(request.messages)).getValue(MESSAGES))
        put(MAX_TOKENS, JsonPrimitive(request.maxTokens))
        text(name = SYSTEM_PROMPT, value = request.systemPrompt)
        request.temperature?.let { value -> put(TEMPERATURE, JsonPrimitive(value)) }
        if (request.stopSequences.isNotEmpty()) {
            put(STOP_SEQUENCES, JsonArray(request.stopSequences.map(::JsonPrimitive)))
        }
        filled(PREFERENCES, request.preferences)
    }

    /**
     * Reads a question. One that hands the model tools is refused, because kapi does not support it.
     *
     * @param key the key its answer has.
     * @param params the parameters of `sampling/createMessage`, which may come from an attacker.
     * @return the question, or why it cannot be asked.
     * @since 2.3.0
     */
    public fun read(key: String, params: JsonObject): Outcome<InputRequest.Sampling, String> = Reading.of {
        val tokens = Reading.countIn(params, MAX_TOKENS)?.takeIf { count -> count in 1..Int.MAX_VALUE }
        require("tools" !in params) { "tools are not supported" }
        InputRequest.Sampling(
            key = key,
            messages = messagesIn(params),
            maxTokens = requireNotNull(tokens) { "$MAX_TOKENS must be a number above zero" }.toInt(),
            systemPrompt = Reading.textOrNull(params, SYSTEM_PROMPT),
            temperature = (params[TEMPERATURE] as? JsonPrimitive)?.doubleOrNull,
            stopSequences = (params[STOP_SEQUENCES] as? JsonArray).orEmpty().mapNotNull { text -> text.textOrNull() },
            preferences = params[PREFERENCES] as? JsonObject ?: Reading.EMPTY,
        )
    }

    /**
     * Writes what the model said.
     *
     * @param answer the answer.
     * @return the result of `sampling/createMessage`.
     * @since 2.3.0
     */
    public fun answer(answer: InputAnswer.Sampled): JsonObject = buildJsonObject {
        val parts = answer.content.map(ContentJson::write)
        text(name = "role", value = "assistant")
        put(Members.CONTENT, parts.singleOrNull() ?: JsonArray(parts))
        text(name = MODEL, value = answer.model)
        text(name = STOP_REASON, value = answer.stopReason)
    }

    /**
     * Reads what the model said.
     *
     * @param value the result of `sampling/createMessage`, which may come from an attacker.
     * @return the answer, or `null` if [value] is none.
     * @since 2.3.0
     */
    public fun answerOrNull(value: JsonElement): InputAnswer.Sampled? {
        val read = Reading.of {
            val members = Reading.objectOf(value, Members.MESSAGE)
            InputAnswer.Sampled(
                content = contentIn(members),
                model = Reading.textIn(members, MODEL),
                stopReason = Reading.textOrNull(members, STOP_REASON),
            )
        }
        return (read as? Outcome.Success)?.value
    }

    private fun contentIn(members: JsonObject): List<Content> {
        val content = members[Members.CONTENT]
        return (content as? JsonArray ?: listOf(content ?: JsonNull)).map(ContentReader::content)
    }

    private fun messagesIn(params: JsonObject): List<PromptMessage> {
        val messages = params[MESSAGES] as? JsonArray
        val spread = messages?.run { JsonArray(flatMap(::partsOf)) } ?: JsonNull
        val read = ReplyReader.prompt(JsonObject(mapOf(MESSAGES to spread)))
        return read.getOrElse { problem -> throw IllegalArgumentException(problem) }.messages
    }

    private fun partsOf(message: JsonElement): List<JsonElement> {
        val members = (message as? JsonObject).orEmpty()
        val parts = members[Members.CONTENT] as? JsonArray ?: return listOf(message)
        return parts.map { part -> JsonObject(members + (Members.CONTENT to part)) }
    }
}
