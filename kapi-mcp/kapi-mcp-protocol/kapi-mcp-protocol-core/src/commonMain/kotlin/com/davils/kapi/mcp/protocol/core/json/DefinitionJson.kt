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

import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.core.prompt.PromptArgument
import com.davils.kapi.mcp.core.prompt.PromptDefinition
import com.davils.kapi.mcp.core.resource.ResourceDefinition
import com.davils.kapi.mcp.core.resource.TemplateDefinition
import com.davils.kapi.mcp.core.tool.ToolDefinition
import com.davils.kapi.mcp.core.tool.ToolHints
import com.davils.kapi.mcp.protocol.core.internal.AnnotationsJson
import com.davils.kapi.mcp.protocol.core.internal.IconJson
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.filled
import com.davils.kapi.mcp.protocol.core.internal.flag
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Writes what a catalog offers the way the Model Context Protocol lists it.
 *
 * Schemas are written as they are, with every keyword a contribution gave them.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object DefinitionJson {
    /**
     * Writes a tool.
     *
     * @param offer the tool and the name it is called by.
     * @return the tool as JSON.
     * @since 2.3.0
     */
    public fun tool(offer: Offer<ToolDefinition>): JsonObject = buildJsonObject {
        val tool = offer.definition
        text(name = Members.NAME, value = offer.name)
        text(name = Members.TITLE, value = tool.title)
        text(name = Members.DESCRIPTION, value = tool.description)
        put("inputSchema", tool.input)
        tool.output?.let { schema -> put("outputSchema", schema) }
        put(Members.ANNOTATIONS, json(tool.hints))
        filled(Members.ICONS, tool.icons.map(IconJson::write))
        filled(Members.META, tool.metadata)
    }

    /**
     * Writes a resource.
     *
     * @param offer the resource.
     * @return the resource as JSON.
     * @since 2.3.0
     */
    public fun resource(offer: Offer<ResourceDefinition>): JsonObject = buildJsonObject {
        val resource = offer.definition
        text(name = Members.URI, value = resource.uri)
        text(name = Members.NAME, value = resource.name)
        text(name = Members.TITLE, value = resource.title)
        text(name = Members.DESCRIPTION, value = resource.description)
        text(name = Members.MEDIA_TYPE, value = resource.mediaType)
        resource.size?.let { size -> put(Members.SIZE, JsonPrimitive(size)) }
        filled(Members.ANNOTATIONS, AnnotationsJson.write(resource.annotations))
        filled(Members.ICONS, resource.icons.map(IconJson::write))
        filled(Members.META, resource.metadata)
    }

    /**
     * Writes a template of resources.
     *
     * @param offer the template.
     * @return the template as JSON.
     * @since 2.3.0
     */
    public fun template(offer: Offer<TemplateDefinition>): JsonObject = buildJsonObject {
        val template = offer.definition
        text(name = "uriTemplate", value = template.uriTemplate)
        text(name = Members.NAME, value = template.name)
        text(name = Members.TITLE, value = template.title)
        text(name = Members.DESCRIPTION, value = template.description)
        text(name = Members.MEDIA_TYPE, value = template.mediaType)
        filled(Members.ANNOTATIONS, AnnotationsJson.write(template.annotations))
        filled(Members.ICONS, template.icons.map(IconJson::write))
        filled(Members.META, template.metadata)
    }

    /**
     * Writes a prompt.
     *
     * @param offer the prompt and the name it is rendered by.
     * @return the prompt as JSON.
     * @since 2.3.0
     */
    public fun prompt(offer: Offer<PromptDefinition>): JsonObject = buildJsonObject {
        val prompt = offer.definition
        text(name = Members.NAME, value = offer.name)
        text(name = Members.TITLE, value = prompt.title)
        text(name = Members.DESCRIPTION, value = prompt.description)
        filled("arguments", prompt.arguments.map(::json))
        filled(Members.ICONS, prompt.icons.map(IconJson::write))
        filled(Members.META, prompt.metadata)
    }

    private fun json(hints: ToolHints): JsonObject = buildJsonObject {
        flag("readOnlyHint", hints.isReadOnly)
        flag("destructiveHint", hints.isDestructive)
        flag("idempotentHint", hints.isIdempotent)
        flag("openWorldHint", hints.isOpenWorld)
    }

    private fun json(argument: PromptArgument): JsonObject = buildJsonObject {
        text(name = Members.NAME, value = argument.name)
        text(name = Members.TITLE, value = argument.title)
        text(name = Members.DESCRIPTION, value = argument.description)
        flag("required", argument.isRequired)
    }
}
