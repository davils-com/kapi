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

import com.davils.kapi.mcp.core.content.Audience
import com.davils.kapi.mcp.core.content.Content

/**
 * One message of a rendered prompt. Immutable.
 *
 * @property role who says it.
 * @property content what is said.
 * @since 2.3.0
 */
public class PromptMessage(public val role: Audience, public val content: Content) {
    /**
     * Compares the role and the content.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same message.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is PromptMessage && role == other.role && content == other.content

    /**
     * Returns the hash code of the message.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = listOf(role, content).hashCode()

    /**
     * Shows the role and the kind of the content.
     *
     * @return the message as text.
     * @since 2.3.0
     */
    override fun toString(): String = "PromptMessage($role, $content)"

    /**
     * Makes messages of text.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * Returns a message of the user.
         *
         * @param text what the user says.
         * @return the message.
         * @since 2.3.0
         */
        public fun user(text: String): PromptMessage = PromptMessage(Audience.User, Content.Text(text))

        /**
         * Returns a message of the model.
         *
         * @param text what the model says.
         * @return the message.
         * @since 2.3.0
         */
        public fun assistant(text: String): PromptMessage = PromptMessage(Audience.Assistant, Content.Text(text))
    }
}
