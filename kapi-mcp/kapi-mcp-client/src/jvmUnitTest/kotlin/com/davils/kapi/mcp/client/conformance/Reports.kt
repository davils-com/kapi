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

package com.davils.kapi.mcp.client.conformance

import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.core.reply.ToolResult
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private const val WHOLE: Double = 100.0

private const val HALF: Double = 50.0

internal fun ContributionBuilder.reports() {
    listOf("test_tool_with_logging", "test_logging_tool").forEach { name ->
        tool(name) {
            description = "Tells what it does"
            hints { isReadOnly = true }
            handle { call ->
                listOf("Tool execution started", "Tool processing data", "Tool execution completed").forEach { text ->
                    call.context.log(LogLevel.Info, text)
                    delay(50.milliseconds)
                }
                ToolResult.text("Told")
            }
        }
    }
    tool("test_tool_with_progress") {
        description = "Shows its progress"
        hints { isReadOnly = true }
        handle { call ->
            listOf(0.0, HALF, WHOLE).forEach { done ->
                call.context.progress(done = done, total = WHOLE)
                delay(50.milliseconds)
            }
            ToolResult.text("Done")
        }
    }
}
