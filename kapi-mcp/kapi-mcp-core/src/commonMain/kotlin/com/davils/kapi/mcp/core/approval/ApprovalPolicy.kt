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

package com.davils.kapi.mcp.core.approval

import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.core.tool.ToolDefinition

/**
 * Decides which calls need an approval. It must decide at once and is called from many coroutines; one that throws
 * forbids the call.
 *
 * @since 2.3.0
 */
public fun interface ApprovalPolicy {
    /**
     * Decides what a call of [tool] needs.
     *
     * @param tool the tool.
     * @param caller who calls.
     * @return what the call needs.
     * @since 2.3.0
     */
    public fun requirementOf(tool: Offer<ToolDefinition>, caller: Caller): ApprovalRequirement

    /**
     * Holds the common policies.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * Lets read-only tools run at once and asks for every other one; the default. It believes the hints of a
         * tool only if its contribution has trusted ones, so every tool of a foreign server asks.
         *
         * @since 2.3.0
         */
        public val READ_ONLY_DIRECT: ApprovalPolicy = ApprovalPolicy { tool, _ ->
            val isHarmless = tool.hasTrustedHints && tool.definition.hints.isReadOnly
            ApprovalRequirement.None.takeIf { isHarmless } ?: ApprovalRequirement.Required
        }

        /**
         * Asks for every tool.
         *
         * @since 2.3.0
         */
        public val ALWAYS: ApprovalPolicy = ApprovalPolicy { _, _ -> ApprovalRequirement.Required }

        /**
         * Asks for none. A model then changes and deletes what it is told to by anything it reads.
         *
         * @since 2.3.0
         */
        public val NEVER: ApprovalPolicy = ApprovalPolicy { _, _ -> ApprovalRequirement.None }
    }
}
