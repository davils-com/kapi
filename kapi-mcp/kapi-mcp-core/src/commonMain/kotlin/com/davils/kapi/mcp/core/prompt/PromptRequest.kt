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

package com.davils.kapi.mcp.core.prompt

import com.davils.kapi.mcp.core.call.CallContext

/**
 * One request to render a prompt. Immutable and thread-safe.
 *
 * @property name the name the prompt has in the catalog.
 * @property arguments the arguments by their names, all of them declared, whose values come from the caller.
 * @property context who asks and what came with the request.
 * @since 2.3.0
 */
public class PromptRequest internal constructor(
    public val name: String,
    public val arguments: Map<String, String>,
    public val context: CallContext,
) {
    /**
     * Shows the prompt and the caller, never the arguments.
     *
     * @return the request as text.
     * @since 2.3.0
     */
    override fun toString(): String = "PromptRequest($name, ${context.caller})"
}
