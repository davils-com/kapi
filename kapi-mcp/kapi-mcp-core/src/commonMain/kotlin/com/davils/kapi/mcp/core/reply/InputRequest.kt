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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject

/**
 * A question to the person who uses the client, asked through [InputRequired].
 *
 * The client shows it and may answer it on its own, so an answer is input of the caller and no proof that a person saw
 * the question. A question never asks for a password, a key or another secret in a form. Immutable.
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
     * What the person is asked, in plain words.
     *
     * @since 2.3.0
     */
    public val message: String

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
    ) : InputRequest {
        private val fields: List<Any?> get() = listOf(key, message, schema)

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
    ) : InputRequest {
        private val fields: List<Any?> get() = listOf(key, message, url)

        override fun equals(other: Any?): Boolean = other is Link && fields == other.fields

        override fun hashCode(): Int = fields.hashCode()

        override fun toString(): String = "Link(${SafeText.quoted(key)})"
    }
}
