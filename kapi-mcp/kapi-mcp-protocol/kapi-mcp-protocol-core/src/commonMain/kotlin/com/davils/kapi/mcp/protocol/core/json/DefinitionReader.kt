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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.core.completion.Completer
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.prompt.PromptBuilder
import com.davils.kapi.mcp.core.prompt.PromptRequest
import com.davils.kapi.mcp.core.prompt.prompt
import com.davils.kapi.mcp.core.reply.PromptReply
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceRequest
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.core.resource.resource
import com.davils.kapi.mcp.core.resource.resourceTemplate
import com.davils.kapi.mcp.core.tool.Tool
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kapi.mcp.core.tool.ToolHints
import com.davils.kapi.mcp.core.tool.tool
import com.davils.kapi.mcp.core.tool.toolHints
import com.davils.kapi.mcp.protocol.core.internal.AnnotationsJson
import com.davils.kapi.mcp.protocol.core.internal.IconJson
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val INPUT: String = "inputSchema"

private const val OUTPUT: String = "outputSchema"

private const val ARGUMENTS: String = "arguments"

/**
 * Reads what a foreign server offers, from the JSON of the protocol. The rules of `kapi-mcp-core` hold for it, so a
 * definition that breaks one is refused with the reason instead of being repaired. A member the protocol does not
 * need and that has the wrong type is left out.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object DefinitionReader {
    /**
     * Reads a tool.
     *
     * @param json the tool.
     * @param handle calls it at its server.
     * @return the tool, or why there is none.
     * @since 2.3.0
     */
    public fun tool(json: JsonObject, handle: suspend (ToolCall) -> ToolReply): Outcome<Tool, String> = Reading.of {
        tool(Reading.textIn(json, Members.NAME)) {
            title = Reading.textOrNull(json, Members.TITLE)
            description = Reading.textOrNull(json, Members.DESCRIPTION)
            input = Reading.objectIn(json, INPUT)
            output = json[OUTPUT]?.let { schema -> Reading.objectOf(schema, OUTPUT) }
            metadata = Reading.metadataIn(json)
            hints(hintsOf(json[Members.ANNOTATIONS] as? JsonObject ?: Reading.EMPTY))
            IconJson.read(json).forEach(::icon)
            handle(handle)
        }
    }

    /**
     * Reads a resource.
     *
     * @param json the resource.
     * @param updates emits whenever its contents changed, or `null` if its server does not tell.
     * @param read reads it at its server.
     * @return the resource, or why there is none.
     * @since 2.3.0
     */
    public fun resource(
        json: JsonObject,
        updates: Flow<Unit>? = null,
        read: suspend (ResourceRequest) -> ResourceReply,
    ): Outcome<Resource, String> = Reading.of {
        resource(uri = Reading.textIn(json, Members.URI), name = Reading.textIn(json, Members.NAME)) {
            title = Reading.textOrNull(json, Members.TITLE)
            description = Reading.textOrNull(json, Members.DESCRIPTION)
            mediaType = Reading.textOrNull(json, Members.MEDIA_TYPE)
            size = Reading.countIn(json, Members.SIZE)
            this.updates = updates
            annotations = AnnotationsJson.read(json)
            metadata = Reading.metadataIn(json)
            IconJson.read(json).forEach(::icon)
            read(read)
        }
    }

    /**
     * Reads a template of resources.
     *
     * @param json the template.
     * @param completer suggests values for its variables, or `null` for a server that does not.
     * @param read reads a resource of it at its server.
     * @return the template, or why there is none.
     * @since 2.3.0
     */
    public fun template(
        json: JsonObject,
        completer: Completer?,
        read: suspend (ResourceRequest) -> ResourceReply,
    ): Outcome<ResourceTemplate, String> = Reading.of {
        resourceTemplate(uriTemplate = Reading.textIn(json, "uriTemplate"), name = Reading.textIn(json, Members.NAME)) {
            title = Reading.textOrNull(json, Members.TITLE)
            description = Reading.textOrNull(json, Members.DESCRIPTION)
            mediaType = Reading.textOrNull(json, Members.MEDIA_TYPE)
            annotations = AnnotationsJson.read(json)
            metadata = Reading.metadataIn(json)
            IconJson.read(json).forEach(::icon)
            completer?.let(::complete)
            read(read)
        }
    }

    /**
     * Reads a prompt.
     *
     * @param json the prompt.
     * @param completer suggests values for its arguments, or `null` for a server that does not.
     * @param render renders it at its server.
     * @return the prompt, or why there is none.
     * @since 2.3.0
     */
    public fun prompt(
        json: JsonObject,
        completer: Completer?,
        render: suspend (PromptRequest) -> PromptReply,
    ): Outcome<Prompt, String> = Reading.of {
        prompt(Reading.textIn(json, Members.NAME)) {
            title = Reading.textOrNull(json, Members.TITLE)
            description = Reading.textOrNull(json, Members.DESCRIPTION)
            metadata = Reading.metadataIn(json)
            (json[ARGUMENTS] as? JsonArray)?.forEach { value -> declare(value) }
            IconJson.read(json).forEach(::icon)
            completer?.let(::complete)
            render(render)
        }
    }

    private fun PromptBuilder.declare(value: JsonElement) {
        val members = Reading.objectOf(value, ARGUMENTS)
        argument(Reading.textIn(members, Members.NAME)) {
            title = Reading.textOrNull(members, Members.TITLE)
            description = Reading.textOrNull(members, Members.DESCRIPTION)
            isRequired = Reading.flagIn(members, "required") == true
        }
    }

    private fun hintsOf(members: JsonObject): ToolHints {
        val isReading = Reading.flagIn(members, "readOnlyHint") == true
        return toolHints {
            isReadOnly = isReading
            isDestructive = Reading.flagIn(members, "destructiveHint").takeUnless { isReading }
            isIdempotent = Reading.flagIn(members, "idempotentHint")
            isOpenWorld = Reading.flagIn(members, "openWorldHint") != false
        }
    }
}
