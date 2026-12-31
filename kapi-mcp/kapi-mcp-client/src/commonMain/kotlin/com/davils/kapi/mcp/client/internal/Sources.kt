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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.header.ParameterHeaders
import com.davils.kapi.mcp.protocol.core.json.DefinitionReader
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.map

private const val NAME: String = "name"

@OptIn(DavilsInternal::class)
internal class Sources(private val handlers: Handlers, private val areHeadersSent: Boolean) {
    val tools: Source<RemoteTool> = Source(
        kind = DefinitionKind.Tool,
        method = MethodNames.LIST_TOOLS,
        member = "tools",
        key = NAME,
        read = ::toolOf,
    )

    val resources: Source<Resource> = Source(
        kind = DefinitionKind.Resource,
        method = MethodNames.LIST_RESOURCES,
        member = "resources",
        key = "uri",
        read = { found ->
            DefinitionReader.resource(found.json, handlers.updatesOf(found.name, found.details), handlers::read)
        },
    )

    val templates: Source<ResourceTemplate> = Source(
        kind = DefinitionKind.Template,
        method = MethodNames.LIST_TEMPLATES,
        member = "resourceTemplates",
        key = "uriTemplate",
        read = { found ->
            val completer = handlers.templateCompleter(found.name, found.details)
            DefinitionReader.template(found.json, completer, handlers::read)
        },
    )

    val prompts: Source<Prompt> = Source(
        kind = DefinitionKind.Prompt,
        method = MethodNames.LIST_PROMPTS,
        member = "prompts",
        key = NAME,
        read = { found ->
            val completer = handlers.promptCompleter(found.name, found.details)
            DefinitionReader.prompt(found.json, completer) { request -> handlers.render(found.name, request) }
        },
    )

    private fun toolOf(found: Found): Outcome<RemoteTool, String> {
        val tool = DefinitionReader.tool(found.json) { call -> handlers.call(found.name, call) }
        return tool.flatMap { read ->
            val headers = ParameterHeaders.of(read.definition.input).takeIf { areHeadersSent }
                ?: Outcome.Success(emptyList())
            headers.map { fields -> RemoteTool(read, fields) }
        }
    }
}
