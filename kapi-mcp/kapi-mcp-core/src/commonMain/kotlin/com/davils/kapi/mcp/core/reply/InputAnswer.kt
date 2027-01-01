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

import com.davils.kapi.mcp.core.content.Content
import com.davils.kapi.mcp.core.internal.JsonSize
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject

/**
 * What a client answered to an [InputRequest]. It is input of the caller and checked like an argument. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface InputAnswer {
    /**
     * What a person said to an [InputRequest.Personal].
     *
     * @since 2.3.0
     */
    public sealed interface Personal : InputAnswer

    /**
     * The person agreed.
     *
     * @property content the fields of a form, unchecked; empty for a link.
     * @since 2.3.0
     */
    public class Accepted(public val content: JsonObject = JsonSize.EMPTY) : Personal {
        override fun equals(other: Any?): Boolean = other is Accepted && content == other.content

        override fun hashCode(): Int = content.hashCode()

        override fun toString(): String = "Accepted(${content.size} fields)"
    }

    /**
     * The person refused, a question of their own or one to the model.
     *
     * @since 2.3.0
     */
    public data object Declined : Personal

    /**
     * The person closed the question without an answer.
     *
     * @since 2.3.0
     */
    public data object Cancelled : Personal

    /**
     * What the model of the client said. It is as trustworthy as the caller, who may have written it.
     *
     * @param content the message of the model, part by part.
     * @property model the name of the model.
     * @property stopReason why the model stopped, such as `endTurn`, `stopSequence` or `maxTokens`, or `null`.
     * @since 2.3.0
     */
    public class Sampled(
        content: List<Content>,
        public val model: String,
        public val stopReason: String? = null,
    ) : InputAnswer {
        /**
         * The message of the model, part by part.
         *
         * @since 2.3.0
         */
        public val content: List<Content> = content.immutableList()

        private val fields: List<Any?> get() = listOf(content, model, stopReason)

        override fun equals(other: Any?): Boolean = other is Sampled && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Sampled(${SafeText.quoted(model)}, ${content.size} parts)"
    }

    /**
     * The folders the client works in.
     *
     * @param folders the folders. A server checks what it may open itself, whatever they say.
     * @since 2.3.0
     */
    public class Roots(folders: List<Root>) : InputAnswer {
        /**
         * The folders.
         *
         * @since 2.3.0
         */
        public val folders: List<Root> = folders.immutableList()

        override fun equals(other: Any?): Boolean = other is Roots && folders == other.folders

        override fun hashCode(): Int = folders.hashCode()

        override fun toString(): String = "Roots(${folders.size} folders)"
    }
}
