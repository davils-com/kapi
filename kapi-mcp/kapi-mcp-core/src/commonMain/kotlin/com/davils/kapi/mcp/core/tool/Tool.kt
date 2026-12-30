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

import com.davils.kapi.mcp.core.ContributionViolationCodes
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * A tool: what a client learns about it and the handler that serves its calls. Declared in a
 * [com.davils.kapi.mcp.core.ContributionBuilder] or made with [tool]. Immutable and thread-safe.
 *
 * Only a catalog calls the handler, so no call goes past its checks.
 *
 * @since 2.3.0
 */
public class Tool internal constructor(builder: ToolBuilder) : Validatable {
    /**
     * What a client learns about the tool.
     *
     * @since 2.3.0
     */
    public val definition: ToolDefinition = ToolDefinition(builder)

    private val declared: (suspend (ToolCall) -> ToolReply)? = builder.handler

    internal val handler: suspend (ToolCall) -> ToolReply get() = checkNotNull(declared) { "A tool has a handler" }

    override fun ValidationScope.validate() {
        with(definition) { validate() }
        if (declared == null) {
            fail("needs a handler, set with handle { }", ContributionViolationCodes.MISSING_HANDLER)
        }
    }

    /**
     * Shows the name of the tool.
     *
     * @return the tool as text.
     * @since 2.3.0
     */
    override fun toString(): String = "Tool(${definition.name})"
}
