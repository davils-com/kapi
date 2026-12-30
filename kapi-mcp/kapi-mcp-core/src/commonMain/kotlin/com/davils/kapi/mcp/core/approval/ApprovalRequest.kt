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
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration

/**
 * A call that waits for an approval. Immutable.
 *
 * What is shown to a person comes from whoever wrote the tool and from the caller: a title or an argument may be
 * misleading on purpose, so an application shows the name, the namespace and the arguments as they are and marks them
 * as foreign.
 *
 * @property id the id of the request, unique and hard to guess.
 * @property tool the tool.
 * @property arguments the arguments the tool gets if the call is approved, after every interceptor.
 * @property caller who calls.
 * @property timeout how long the request waits before the call is refused.
 * @since 2.3.0
 */
public class ApprovalRequest internal constructor(
    public val id: String,
    public val tool: Offer<ToolDefinition>,
    public val arguments: JsonObject,
    public val caller: Caller,
    public val timeout: Duration,
) {
    /**
     * Shows the tool and the caller, never the arguments.
     *
     * @return the request as text.
     * @since 2.3.0
     */
    override fun toString(): String = "ApprovalRequest($id, ${tool.name}, $caller)"
}
