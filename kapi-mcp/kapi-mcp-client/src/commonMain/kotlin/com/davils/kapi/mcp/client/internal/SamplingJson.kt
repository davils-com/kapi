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

import com.davils.kapi.mcp.client.question.SamplingRequest
import com.davils.kapi.mcp.client.question.SamplingResult
import com.davils.kapi.mcp.protocol.core.json.ContentJson
import com.davils.kapi.mcp.protocol.core.json.ReplyReader
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.map
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

private const val MESSAGES: String = "messages"

private const val CONTENT: String = "content"

private const val PROBLEM: String = "maxTokens must be above zero, and tools are not supported"

internal object SamplingJson {
    private val EMPTY: JsonObject = JsonObject(emptyMap())

    fun read(server: String, demand: Demand): Outcome<SamplingRequest, String> {
        val params = demand.params
        val tokens = (params["maxTokens"] as? JsonPrimitive)?.intOrNull ?: 0
        if (tokens <= 0 || "tools" in params) return Outcome.Failure(PROBLEM)
        val prompt = ReplyReader.prompt(JsonObject(mapOf(MESSAGES to spread(params[MESSAGES]))))
        return prompt.map { read ->
            SamplingRequest(
                server = server,
                messages = read.messages,
                maxTokens = tokens,
                systemPrompt = Replies.textIn(params, "systemPrompt"),
                temperature = (params["temperature"] as? JsonPrimitive)?.doubleOrNull,
                stopSequences = textsIn(params["stopSequences"]),
                preferences = params["modelPreferences"] as? JsonObject ?: EMPTY,
                subject = demand.origin.subject,
                caller = demand.origin.caller,
            )
        }
    }

    fun write(result: SamplingResult): JsonObject = buildJsonObject {
        put("role", JsonPrimitive("assistant"))
        put(CONTENT, ContentJson.write(result.content))
        put("model", JsonPrimitive(result.model))
        result.stopReason?.let { reason -> put("stopReason", JsonPrimitive(reason)) }
    }

    private fun spread(messages: JsonElement?): JsonElement {
        val entries = messages as? JsonArray ?: return JsonNull
        return JsonArray(entries.flatMap(::partsOf))
    }

    private fun partsOf(message: JsonElement): List<JsonElement> {
        val members = (message as? JsonObject).orEmpty()
        val parts = members[CONTENT] as? JsonArray ?: return listOf(message)
        return parts.map { part -> JsonObject(members + (CONTENT to part)) }
    }

    private fun textsIn(value: JsonElement?): List<String> {
        val texts = (value as? JsonArray).orEmpty().filterIsInstance<JsonPrimitive>()
        return texts.map(JsonPrimitive::content)
    }
}
