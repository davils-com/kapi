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

import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.types.CallToolRequest
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.GetPromptResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ProgressNotification
import io.modelcontextprotocol.kotlin.sdk.types.ProgressNotificationParams
import io.modelcontextprotocol.kotlin.sdk.types.PromptArgument
import io.modelcontextprotocol.kotlin.sdk.types.PromptMessage
import io.modelcontextprotocol.kotlin.sdk.types.ReadResourceResult
import io.modelcontextprotocol.kotlin.sdk.types.Role
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.TextResourceContents
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.jsonObject

internal fun foreignNotes(): Server {
    val capabilities = ServerCapabilities(
        tools = ServerCapabilities.Tools(),
        resources = ServerCapabilities.Resources(),
        prompts = ServerCapabilities.Prompts(),
    )
    val server = Server(Implementation(name = "foreign", version = "1"), ServerOptions(capabilities))
    server.tools()
    server.readings()
    return server
}

private fun Server.tools() {
    addTool(
        name = "t_echo",
        description = "Says it.",
        inputSchema = ToolSchema(properties = objectOf(ECHO_SCHEMA).getValue("properties").jsonObject),
        toolAnnotations = ToolAnnotations(readOnlyHint = true),
    ) { request -> CallToolResult(listOf(TextContent(request.arguments?.toString().orEmpty()))) }
    addTool(name = "t_count", description = "Counts.") { request ->
        progressOf(request)?.let { progress -> notification(progress) }
        CallToolResult(content = emptyList(), structuredContent = objectOf("""{"done":2}"""))
    }
}

private fun progressOf(request: CallToolRequest): ProgressNotification? {
    val token = request.params.meta?.progressToken ?: return null
    val params = ProgressNotificationParams(progressToken = token, progress = 1.0, total = 2.0, message = "half")
    return ProgressNotification(params)
}

private fun Server.readings() {
    addResource(uri = TODAY, name = "today", description = "The note of today.") { request ->
        ReadResourceResult(listOf(TextResourceContents(text = "Buy milk", uri = request.uri)))
    }
    addResourceTemplate(uriTemplate = DAY, name = "day", description = "A note.") { request, variables ->
        ReadResourceResult(listOf(TextResourceContents(text = variables.getValue("day"), uri = request.uri)))
    }
    val name = PromptArgument(name = "name", required = true)
    addPrompt(name = "t_greet", description = "Greets.", arguments = listOf(name)) { request ->
        val text = "Hello ${request.arguments?.get("name").orEmpty()}"
        GetPromptResult(messages = listOf(PromptMessage(Role.User, TextContent(text))))
    }
}
