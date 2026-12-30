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

package com.davils.kapi.mcp.core.completion

import com.davils.kapi.mcp.core.call.CallContext

/**
 * What a person is filling in. Every text comes from the caller. Immutable and thread-safe.
 *
 * @property argument the name of the argument or the variable, always a declared one.
 * @property value what was typed so far.
 * @property resolved the values of the other arguments that are known already.
 * @property context who asks and what came with the request.
 * @since 2.3.0
 */
public class CompletionRequest internal constructor(
    public val argument: String,
    public val value: String,
    public val resolved: Map<String, String>,
    public val context: CallContext,
) {
    /**
     * Shows the argument and the caller, never a value.
     *
     * @return the request as text.
     * @since 2.3.0
     */
    override fun toString(): String = "CompletionRequest($argument, ${context.caller})"
}
