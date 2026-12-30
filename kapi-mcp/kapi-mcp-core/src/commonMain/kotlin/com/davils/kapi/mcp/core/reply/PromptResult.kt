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
import com.davils.kore.core.collection.immutableList

/**
 * A rendered prompt. Immutable.
 *
 * @param messages the messages, in the order they are said.
 * @property description what the prompt does with these arguments, or `null`.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class PromptResult(messages: List<PromptMessage>, public val description: String? = null) : PromptReply {
    /**
     * The messages, in the order they are said.
     *
     * @since 2.3.0
     */
    public val messages: List<PromptMessage> = messages.immutableList()

    /**
     * Compares the messages and the description.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same result.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean =
        other is PromptResult && messages == other.messages && description == other.description

    /**
     * Returns the hash code of the result.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = listOf(messages, description).hashCode()

    /**
     * Shows how many messages the prompt has.
     *
     * @return the result as text.
     * @since 2.3.0
     */
    override fun toString(): String = "PromptResult(${messages.size} messages)"
}
