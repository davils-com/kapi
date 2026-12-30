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

package com.davils.kapi.mcp.core.catalog

import com.davils.kapi.mcp.core.prompt.PromptDefinition
import com.davils.kapi.mcp.core.remote.RemoteServer
import com.davils.kapi.mcp.core.resource.ResourceDefinition
import com.davils.kapi.mcp.core.resource.TemplateDefinition
import com.davils.kapi.mcp.core.tool.ToolDefinition

/**
 * What a catalog offers at one moment. Every list is sorted by name, so two catalogs with the same contributions show
 * the same, in whatever order they were added. Immutable.
 *
 * @property tools the tools.
 * @property resources the resources with a fixed URI.
 * @property templates the templates of resources.
 * @property prompts the prompts.
 * @property servers the foreign servers the contributions ask for.
 * @property instructions the instructions of every contribution by its namespace.
 * @since 2.3.0
 */
public class CatalogSnapshot internal constructor(
    public val tools: List<Offer<ToolDefinition>>,
    public val resources: List<Offer<ResourceDefinition>>,
    public val templates: List<Offer<TemplateDefinition>>,
    public val prompts: List<Offer<PromptDefinition>>,
    public val servers: List<Offer<RemoteServer>>,
    public val instructions: Map<String, String>,
) {
    private val fields: List<Any?> get() = listOf(tools, resources, templates, prompts, servers, instructions)

    internal fun filtered(isVisible: (Offer<*>) -> Boolean): CatalogSnapshot = CatalogSnapshot(
        tools = tools.filter(isVisible),
        resources = resources.filter(isVisible),
        templates = templates.filter(isVisible),
        prompts = prompts.filter(isVisible),
        servers = emptyList(),
        instructions = instructions,
    )

    /**
     * Compares everything the snapshot holds.
     *
     * @param other the object to compare with.
     * @return whether [other] offers the same.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is CatalogSnapshot && fields == other.fields

    /**
     * Returns the hash code of the snapshot.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows how much the snapshot holds.
     *
     * @return the snapshot as text.
     * @since 2.3.0
     */
    override fun toString(): String = "CatalogSnapshot(tools=${tools.size}, resources=${resources.size}, " +
        "templates=${templates.size}, prompts=${prompts.size}, servers=${servers.size})"
}
