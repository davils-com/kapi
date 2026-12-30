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

package com.davils.kapi.mcp.core.tool

import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.internal.JsonSize
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Declares a [Tool]. Not thread-safe; the tool it builds is.
 *
 * @property name see [ToolDefinition.name].
 * @since 2.3.0
 */
@DavilsDsl
public class ToolBuilder internal constructor(public val name: String) : ValidatingBuilder<Tool>() {
    override val subject: String get() = "tool"

    internal var hints: ToolHints = ToolHintsBuilder().build()
        private set

    internal val icons: MutableList<Icon> = mutableListOf()

    internal var handler: (suspend (ToolCall) -> ToolReply)? = null
        private set

    /**
     * See [ToolDefinition.title].
     *
     * @since 2.3.0
     */
    public var title: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ToolDefinition.description].
     *
     * @since 2.3.0
     */
    public var description: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ToolDefinition.isApprovalRequired]; `false` by default.
     *
     * @since 2.3.0
     */
    public var isApprovalRequired: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ToolDefinition.input]; an object without any member by default.
     *
     * @since 2.3.0
     */
    public var input: JsonObject = NO_ARGUMENTS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ToolDefinition.output].
     *
     * @since 2.3.0
     */
    public var output: JsonObject? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ToolDefinition.metadata].
     *
     * @since 2.3.0
     */
    public var metadata: JsonObject = JsonSize.EMPTY
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Declares what the tool does to its surroundings; see [ToolHints].
     *
     * @param block the hints.
     * @since 2.3.0
     */
    public fun hints(block: ToolHintsBuilder.() -> Unit) {
        nested(builder = ToolHintsBuilder(), property = ToolDefinition::hints, block = block)?.let { hints = it }
    }

    /**
     * Takes [hints] as they are.
     *
     * @param hints the hints, such as those of another tool.
     * @since 2.3.0
     */
    public fun hints(hints: ToolHints) {
        checkOpen()
        this.hints = hints
    }

    /**
     * Adds an icon.
     *
     * @param icon the icon.
     * @since 2.3.0
     */
    public fun icon(icon: Icon) {
        checkOpen()
        icons += icon
    }

    /**
     * Sets what serves the calls. The catalog calls [handler] with arguments that match [input], within its time
     * limit and possibly from many coroutines at once. What it throws never reaches the caller, who only learns that
     * the tool failed; a failure the model should correct is returned with
     * [com.davils.kapi.mcp.core.reply.ToolResult.failure].
     *
     * @param handler serves a call.
     * @since 2.3.0
     */
    public fun handle(handler: suspend (ToolCall) -> ToolReply) {
        checkOpen()
        this.handler = handler
    }

    override fun assemble(): Tool = Tool(this)

    private companion object {
        val NO_ARGUMENTS: JsonObject =
            JsonObject(mapOf("type" to JsonPrimitive("object"), "additionalProperties" to JsonPrimitive(false)))
    }
}
