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

import com.davils.kapi.mcp.core.call.CallContext
import kotlinx.serialization.json.JsonObject

/**
 * One call of a tool, as its handler and the interceptors see it. Immutable and thread-safe.
 *
 * @property name the name the tool has in the catalog.
 * @property definition what the tool declares.
 * @property arguments the arguments, which match the input schema of the tool and still come from the caller.
 * @property context who calls and what came with the call.
 * @since 2.3.0
 */
public class ToolCall internal constructor(
    public val name: String,
    public val definition: ToolDefinition,
    public val arguments: JsonObject,
    public val context: CallContext,
) {
    /**
     * Returns the call with other arguments, for an interceptor that completes or corrects them. The catalog checks
     * them against the schema again before the tool runs.
     *
     * @param arguments the arguments.
     * @return the call.
     * @since 2.3.0
     */
    public fun withArguments(arguments: JsonObject): ToolCall =
        ToolCall(name = name, definition = definition, arguments = arguments, context = context)

    /**
     * Shows the tool and the caller, never the arguments.
     *
     * @return the call as text.
     * @since 2.3.0
     */
    override fun toString(): String = "ToolCall($name, ${context.caller})"
}
