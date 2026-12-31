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

package com.davils.kapi.mcp.client.question

import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject

/**
 * What a server wants from the model of the application. Everything in it comes from the server and may be meant to
 * mislead the model. Immutable.
 *
 * @property server the name the application gave the server.
 * @param messages the messages before the one the model writes, from the oldest to the newest.
 * @property maxTokens the most tokens the model may write.
 * @property systemPrompt what the server wants the model to know before, or `null`. The application need not use it.
 * @property temperature how much the model may vary, or `null`.
 * @param stopSequences the texts that end the message of the model.
 * @property preferences what the server prefers in a model, as the protocol writes it.
 * @property subject the tool, the prompt or the resource that needs it, or `null` if an older server does not say it.
 * @property caller who called it, or `null` if an older server does not say it.
 * @since 2.3.0
 */
public class SamplingRequest(
    public val server: String,
    messages: List<PromptMessage>,
    public val maxTokens: Int,
    public val systemPrompt: String? = null,
    public val temperature: Double? = null,
    stopSequences: List<String> = emptyList(),
    public val preferences: JsonObject = JsonObject(emptyMap()),
    public val subject: String? = null,
    public val caller: Caller? = null,
) {
    /**
     * The messages before the one the model writes, from the oldest to the newest.
     *
     * @since 2.3.0
     */
    public val messages: List<PromptMessage> = messages.immutableList()

    /**
     * The texts that end the message of the model.
     *
     * @since 2.3.0
     */
    public val stopSequences: List<String> = stopSequences.immutableList()

    override fun toString(): String = "SamplingRequest(${SafeText.quoted(server)}, ${messages.size} messages)"
}
