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

import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.ToolResult

private const val UNNAMED: String = "Throwable"

internal fun typeOf(failure: Throwable): String = failure::class.simpleName ?: UNNAMED

internal fun labelOf(outcome: CallOutcome<*>): String = when (outcome) {
    is CallOutcome.Answered -> labelOf(outcome.reply)
    is CallOutcome.Unknown -> "unknown"
    is CallOutcome.Invalid -> "invalid"
    is CallOutcome.Refused -> "refused"
    is CallOutcome.Unavailable -> "unavailable"
    is CallOutcome.TimedOut -> "timed_out"
    is CallOutcome.Failed -> "failed"
}

private fun labelOf(reply: Any): String {
    if (reply is InputRequired) return "input_required"
    return "tool_error".takeIf { reply is ToolResult && reply.isError } ?: "answered"
}
