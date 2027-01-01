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
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.ToolResult
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val DURATION: String = """{"type":"object","properties":{"seconds":{"type":"number"},"label":{}}}"""

private const val CONFIRMED: String = "confirmed"

internal fun ContributionBuilder.jobs() {
    tool("greet") {
        description = "Greets at once"
        input = schemaOf(textArgument("name"))
        hints { isReadOnly = true }
        handle { call -> ToolResult.text("Hello, ${call.arguments.getValue("name").jsonPrimitive.content}!") }
    }
    tool("slow_compute") {
        description = "Takes its time"
        input = schemaOf(DURATION)
        hints { isReadOnly = true }
        handle { call ->
            val length = (call.arguments["seconds"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
            delay(length.seconds)
            ToolResult.text("Computed in $length seconds")
        }
    }
    tool("failing_job") {
        description = "Fails after a while"
        hints { isReadOnly = true }
        handle {
            delay(1.seconds)
            ToolResult.failure("The job failed")
        }
    }
    tool("protocol_error_job") {
        description = "Breaks"
        hints { isReadOnly = true }
        handle {
            delay(400.milliseconds)
            error("The job broke")
        }
    }
    mapOf("confirm_delete" to listOf("confirm"), "multi_input" to listOf("first", "second")).forEach { [name, keys] ->
        tool(name) {
            description = "Asks while it runs"
            input = schemaOf("""{"type":"object"}""")
            hints { isReadOnly = true }
            handle { call ->
                delay(400.milliseconds)
                val questions = keys.map { key ->
                    askFor(key = key, message = "Go on with $key?", field = CONFIRMED, type = "boolean")
                }
                val isAnswered = keys.all(call.context.answers::containsKey)
                ToolResult.text("Confirmed").takeIf { isAnswered } ?: InputRequired(questions)
            }
        }
    }
    tool("test_tool_with_task") {
        description = "Asks first and takes its time then"
        hints { isReadOnly = true }
        handle { call ->
            val name = fieldIn(context = call.context, key = USER_NAME, field = "name")
            name?.let { found ->
                delay(1.seconds)
                ToolResult.text("Done for $found")
            } ?: InputRequired(listOf(nameQuestion()))
        }
    }
}
