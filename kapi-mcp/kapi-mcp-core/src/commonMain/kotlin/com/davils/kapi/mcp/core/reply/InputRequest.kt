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

package com.davils.kapi.mcp.core.reply

import com.davils.kapi.mcp.core.internal.JsonSize
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

/**
 * A question to a client, asked through [InputRequired]: to the person who uses it, to its model or to the client
 * itself.
 *
 * The client may answer it on its own, so an answer is input of the caller and no proof that a person saw the
 * question. [com.davils.kapi.mcp.core.call.CallContext.askable] says what a client answers. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface InputRequest {
    /**
     * The name of the question, unique within its reply, under which its answer comes back.
     *
     * @since 2.3.0
     */
    public val key: String

    /**
     * What the question asks for.
     *
     * @since 2.3.0
     */
    public val kind: InputKind

    /**
     * A question to the person who uses the client, answered with [InputAnswer.Accepted], [InputAnswer.Declined] or
     * [InputAnswer.Cancelled]. It never asks for a password, a key or another secret in a form.
     *
     * @since 2.3.0
     */
    public sealed interface Personal : InputRequest {
        /**
         * What the person reads.
         *
         * @since 2.3.0
         */
        public val message: String
    }

    /**
     * A form.
     *
     * @property schema the fields, a JSON Schema of an object whose properties are texts, numbers, flags and choices
     * without nesting.
     * @since 2.3.0
     */
    public class Form(
        override val key: String,
        override val message: String,
        public val schema: JsonObject,
    ) : Personal {
        private val fields: List<Any?> get() = listOf(key, message, schema)

        /**
         * What the fields hold before a person changes them, by their names; a field without a value is left out.
         *
         * @since 2.3.0
         */
        public val defaults: JsonObject = defaultsIn(schema)

        override val kind: InputKind get() = InputKind.Form

        override fun equals(other: Any?): Boolean = other is Form && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Form(${SafeText.quoted(key)})"
    }

    /**
     * A page the person must visit, such as one that takes a password, so that neither the client nor the model sees
     * what is entered there.
     *
     * @property url the address of the page.
     * @since 2.3.0
     */
    public class Link(
        override val key: String,
        override val message: String,
        public val url: String,
    ) : Personal {
        private val fields: List<Any?> get() = listOf(key, message, url)

        override val kind: InputKind get() = InputKind.Link

        override fun equals(other: Any?): Boolean = other is Link && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Link(${SafeText.quoted(key)})"
    }

    /**
     * A message the model of the client shall write, answered with [InputAnswer.Sampled], or with
     * [InputAnswer.Declined] if a person did not allow it. The version 2026-07-28 of the protocol advises against it
     * and has servers ask a model of their own.
     *
     * @param messages the messages before the one the model writes, from the oldest to the newest.
     * @property maxTokens the most tokens the model may write.
     * @property systemPrompt what the model shall know before, or `null`. The client need not use it.
     * @property temperature how much the model may vary, or `null`.
     * @param stopSequences the texts that end the message of the model.
     * @property preferences what is preferred in a model, as the protocol writes it.
     * @throws IllegalArgumentException if [maxTokens] is not above zero.
     * @since 2.3.0
     */
    public class Sampling(
        override val key: String,
        messages: List<PromptMessage>,
        public val maxTokens: Int,
        public val systemPrompt: String? = null,
        public val temperature: Double? = null,
        stopSequences: List<String> = emptyList(),
        public val preferences: JsonObject = JsonSize.EMPTY,
    ) : InputRequest {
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

        private val fields: List<Any?>
            get() = listOf(key, messages, maxTokens, systemPrompt, temperature, stopSequences, preferences)

        override val kind: InputKind get() = InputKind.Sampling

        init {
            require(maxTokens > 0) { "A model must be allowed to write a token" }
        }

        override fun equals(other: Any?): Boolean = other is Sampling && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Sampling(${SafeText.quoted(key)}, ${messages.size} messages)"
    }

    /**
     * The folders the client works in, answered with [InputAnswer.Roots]. The version 2026-07-28 of the protocol
     * advises against it and has servers take folders as arguments.
     *
     * @since 2.3.0
     */
    public class Roots(override val key: String) : InputRequest {
        override val kind: InputKind get() = InputKind.Roots

        override fun equals(other: Any?): Boolean = other is Roots && key == other.key

        override fun hashCode(): Int = key.hashCode()

        override fun toString(): String = "Roots(${SafeText.quoted(key)})"
    }
}

private fun defaultsIn(schema: JsonObject): JsonObject = buildJsonObject {
    val properties = schema["properties"] as? JsonObject
    properties.orEmpty().forEach { [name, property] ->
        (property as? JsonObject)?.get("default")?.let { value -> put(name, value) }
    }
}
