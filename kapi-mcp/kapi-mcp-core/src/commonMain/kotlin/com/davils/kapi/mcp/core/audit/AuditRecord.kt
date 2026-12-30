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

package com.davils.kapi.mcp.core.audit

import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.core.tool.ToolDefinition
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration

/**
 * One entry of the audit of a catalog. Immutable.
 *
 * @property callId the id of the call, shared by its entries.
 * @property stage what happened.
 * @property tool the tool.
 * @property arguments the arguments, as they came or, once the call was approved, as the tool gets them. They may hold
 * personal data and secrets, which the audit of the application masks as its rules ask.
 * @property caller who called.
 * @property approvedBy who approved the call, or `null` if it needed no approval, has none or the gate named nobody.
 * @property outcome how the call ended, such as `answered`, `tool_error` or `refused`; `null` while it starts.
 * @property duration how long the tool ran, or `null` unless it [AuditStage.Finished].
 * @since 2.3.0
 */
public class AuditRecord internal constructor(
    public val callId: String,
    public val stage: AuditStage,
    public val tool: Offer<ToolDefinition>,
    public val arguments: JsonObject,
    public val caller: Caller,
    public val approvedBy: String?,
    public val outcome: String?,
    public val duration: Duration?,
) {
    /**
     * Shows the call without its arguments.
     *
     * @return the record as text.
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    override fun toString(): String = "AuditRecord($callId, $stage, ${tool.name}, $caller, " +
        "approvedBy=${approvedBy?.let(SafeText::quoted) ?: "none"}, outcome=${outcome ?: "none"}, duration=${duration ?: "none"})"
}
