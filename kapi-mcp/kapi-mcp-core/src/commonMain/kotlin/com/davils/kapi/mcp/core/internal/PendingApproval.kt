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

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.tool.ToolCall
import kotlin.time.ComparableTimeMark

internal class PendingApproval(
    private val gate: CallGate,
    private val call: ToolCall,
    val expiry: ComparableTimeMark,
    val isGranted: Boolean,
    val approvedBy: String?,
) {
    fun isFor(tool: BoundTool, other: ToolCall): Boolean {
        val isSameTool = gate === tool.gate && call.name == other.name
        return isSameTool && call.arguments == other.arguments && isBy(other.context.caller)
    }

    fun isBy(caller: Caller): Boolean = call.context.caller.isSameAs(caller)
}
