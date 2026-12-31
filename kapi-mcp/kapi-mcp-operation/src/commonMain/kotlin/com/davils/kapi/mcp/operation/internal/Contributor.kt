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

package com.davils.kapi.mcp.operation.internal

import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.resource.ResourceRequest
import com.davils.kapi.mcp.operation.OperationCaller
import com.davils.kapi.mcp.operation.OperationTool
import com.davils.kapi.mcp.operation.OperationsBuilder
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

private const val VARIABLE: Char = '{'

internal class Contributor(
    private val target: ContributionBuilder,
    private val caller: OperationCaller,
    settings: OperationsBuilder,
) {
    private val answers: Answers = Answers(settings)

    fun contribute(tool: OperationTool) {
        val uri = tool.uri ?: return contributeTool(tool)
        if (VARIABLE in uri) return contributeTemplate(tool, uri)
        contributeResource(tool, uri)
    }

    private fun contributeResource(tool: OperationTool, uri: String) {
        val assembly = RequestAssembly(tool)
        target.resource(uri, tool.name) {
            title = tool.title
            description = tool.description
            mediaType = tool.mediaType
            read { request -> read(assembly, request) }
        }
    }

    private fun contributeTemplate(tool: OperationTool, uri: String) {
        val assembly = RequestAssembly(tool)
        target.template(uriTemplate = uri, name = tool.name) {
            title = tool.title
            description = tool.description
            mediaType = tool.mediaType
            read { request -> read(assembly, request) }
        }
    }

    private fun contributeTool(tool: OperationTool) {
        val assembly = RequestAssembly(tool)
        target.tool(tool.name) {
            title = tool.title
            description = tool.description
            input = tool.input
            output = tool.output
            isApprovalRequired = tool.isApprovalRequired
            hints(tool.hints)
            handle { call -> run(tool, assembly, call.arguments) }
        }
    }

    private suspend fun run(
        tool: OperationTool,
        assembly: RequestAssembly,
        arguments: Map<String, JsonElement>,
    ): ToolResult = answers.toolResultOf(tool, exchanged(assembly, arguments))

    private suspend fun read(assembly: RequestAssembly, request: ResourceRequest): ResourceReply {
        val arguments = request.variables.mapValues { [_, text] -> JsonPrimitive(text) }
        return answers.resourceReplyOf(request.uri, exchanged(assembly, arguments))
    }

    private suspend fun exchanged(assembly: RequestAssembly, arguments: Map<String, JsonElement>): Exchange =
        when (val request = assembly.assemble(arguments)) {
            is Outcome.Failure -> Exchange.Failed(request.failure)
            is Outcome.Success -> caller.execute(request.value)
        }
}
