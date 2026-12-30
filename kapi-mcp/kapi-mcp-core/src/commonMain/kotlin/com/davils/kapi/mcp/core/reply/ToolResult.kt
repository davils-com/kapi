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
import kotlinx.serialization.json.JsonObject

/**
 * The result of a tool, for the model and the program that called it. Immutable.
 *
 * @param content what the model reads. If it is empty while [structured] is set, a server sends the JSON of
 * [structured] as text too, for clients that do not read structured results.
 * @property structured the result as data, which must match the output schema of the tool if it has one, or `null`.
 * @property isError whether the tool failed in a way the model may correct, such as by other arguments. Its content
 * then says why and reaches the model as it is, so it must hold nothing internal.
 * @property metadata what the protocol calls `_meta`, data for the client that the model does not see.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class ToolResult(
    content: List<Content>,
    public val structured: JsonObject? = null,
    public val isError: Boolean = false,
    public val metadata: JsonObject = JsonSize.EMPTY,
) : ToolReply {
    /**
     * What the model reads.
     *
     * @since 2.3.0
     */
    public val content: List<Content> = content.immutableList()

    private val fields: List<Any?> get() = listOf(content, structured, isError, metadata)

    /**
     * Compares the content, the data and whether it is an error.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same result.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is ToolResult && fields == other.fields

    /**
     * Returns the hash code of the result.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the size of the result, never what it holds.
     *
     * @return the result as text.
     * @since 2.3.0
     */
    override fun toString(): String =
        "ToolResult(${content.size} parts, isStructured=${structured != null}, isError=$isError)"

    /**
     * Makes the common results.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * Returns a result of one text.
         *
         * @param text the text.
         * @return the result.
         * @since 2.3.0
         */
        public fun text(text: String): ToolResult = ToolResult(listOf(Content.Text(text)))

        /**
         * Returns a result of data.
         *
         * @param value the data, which must match the output schema of the tool if it has one.
         * @return the result.
         * @since 2.3.0
         */
        public fun structured(value: JsonObject): ToolResult = ToolResult(content = emptyList(), structured = value)

        /**
         * Returns a failure the model may correct.
         *
         * @param reason why the tool failed, written for the model and free of anything internal.
         * @return the result.
         * @since 2.3.0
         */
        public fun failure(reason: String): ToolResult =
            ToolResult(content = listOf(Content.Text(reason)), isError = true)
    }
}
