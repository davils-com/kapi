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

package com.davils.kapi.mcp.client.fixture

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.PromptMessage
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult

internal const val SPACE: String = "t"

internal const val TODAY: String = "note://today"

internal const val DAY: String = "note://day/{day}"

internal const val ECHO_SCHEMA: String =
    """{"type":"object","properties":{"value":{"type":"number"},"city":{"type":"string","x-mcp-header":"City"}}}"""

internal fun notes(): Contribution = contribution(SPACE) {
    instructions = "Notes are short."
    tool("echo") {
        input = objectOf(ECHO_SCHEMA)
        hints { isReadOnly = true }
        handle { call -> ToolResult.text(call.arguments.toString()) }
    }
    tool("count") {
        hints { isReadOnly = true }
        handle { call ->
            call.context.progress(done = 1.0, total = 2.0, message = "half")
            ToolResult.structured(objectOf("""{"done":2}"""))
        }
    }
    readings()
}

private fun ContributionBuilder.readings() {
    resource(uri = TODAY, name = "today") {
        read { request -> ResourceResult(listOf(ResourceContents.Text(uri = request.uri, text = "Buy milk"))) }
    }
    template(uriTemplate = DAY, name = "day") {
        read { request ->
            val day = request.variables["day"].orEmpty()
            val found = ResourceResult(listOf(ResourceContents.Text(uri = request.uri, text = day)))
            found.takeIf { day.endsWith("day") } ?: ResourceMissing
        }
        complete { request -> Completion(listOf(request.value + "day")) }
    }
    prompt("greet") {
        argument("name") { isRequired = true }
        render { request -> PromptResult(listOf(PromptMessage.user("Hello ${request.arguments["name"]}"))) }
    }
}
