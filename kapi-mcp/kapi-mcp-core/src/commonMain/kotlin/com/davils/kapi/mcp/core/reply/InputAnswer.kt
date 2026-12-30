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
import kotlinx.serialization.json.JsonObject

/**
 * The answer to an [InputRequest]. It comes from the caller and is checked by whoever reads it, like an argument.
 * Immutable.
 *
 * @since 2.3.0
 */
public sealed interface InputAnswer {
    /**
     * The person agreed.
     *
     * @property content the fields of a form, unchecked; empty for a link.
     * @since 2.3.0
     */
    public class Accepted(public val content: JsonObject = JsonSize.EMPTY) : InputAnswer {
        override fun equals(other: Any?): Boolean = other is Accepted && content == other.content

        override fun hashCode(): Int = content.hashCode()

        override fun toString(): String = "Accepted(${content.size} fields)"
    }

    /**
     * The person refused.
     *
     * @since 2.3.0
     */
    public data object Declined : InputAnswer

    /**
     * The person closed the question without an answer.
     *
     * @since 2.3.0
     */
    public data object Cancelled : InputAnswer
}
