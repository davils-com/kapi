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

package com.davils.kapi.mcp.core

import com.davils.kapi.mcp.core.call.CallInterceptor
import com.davils.kapi.mcp.core.internal.DefinitionRules.hasText
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.remote.RemoteServer
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.core.tool.Tool
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.naming.NameRule
import com.davils.kore.core.naming.nameRule
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.unique
import com.davils.kore.core.validation.violation.ViolationCode
import kotlin.reflect.KProperty

private const val NAMESPACE_MESSAGE: String =
    "must hold lower-case letters, digits and single hyphens and start with a letter, such as file-tools"

private const val TOO_MANY_MESSAGE: String = "must hold at most ${ContributionLimits.MAX_ENTRIES} entries"

private val namespaceRule: NameRule = nameRule {
    isStrict = true
    maxLength = ContributionLimits.MAX_NAMESPACE_LENGTH
    example = "file-tools"
}

/**
 * What one part of an application, such as a plugin, adds to a [com.davils.kapi.mcp.core.catalog.Catalog]: tools,
 * resources, prompts, interceptors and foreign servers under one namespace. Made with [contribution].
 *
 * A contribution is a value: it starts nothing, holds no connection and knows no catalog, so it can be handed through
 * the extension point of a plugin system and added, drained and removed while an application runs. Immutable and
 * thread-safe; its handlers are called from many coroutines at once.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class Contribution internal constructor(builder: ContributionBuilder) : Validatable {
    /**
     * The name of the contribution, unique in a catalog, which by default starts the names of its tools and prompts.
     *
     * @since 2.3.0
     */
    public val namespace: String = builder.namespace

    /**
     * How a model should use what the contribution holds, or `null`; a server shows it to its clients.
     *
     * @since 2.3.0
     */
    public val instructions: String? = builder.instructions

    /**
     * Whether an approval may rely on the hints of the tools. It is `false` for tools whose definitions come from
     * outside of the application, because a foreign server could call a destructive tool read-only.
     *
     * @since 2.3.0
     */
    public val hasTrustedHints: Boolean = builder.hasTrustedHints

    /**
     * The tools, in the order they were declared.
     *
     * @since 2.3.0
     */
    public val tools: List<Tool> = builder.tools.immutableList()

    /**
     * The resources with a fixed URI, in the order they were declared.
     *
     * @since 2.3.0
     */
    public val resources: List<Resource> = builder.resources.immutableList()

    /**
     * The templates of resources, in the order they were declared.
     *
     * @since 2.3.0
     */
    public val templates: List<ResourceTemplate> = builder.templates.immutableList()

    /**
     * The prompts, in the order they were declared.
     *
     * @since 2.3.0
     */
    public val prompts: List<Prompt> = builder.prompts.immutableList()

    /**
     * What takes part in calls of tools, in the order it was declared; see
     * [com.davils.kapi.mcp.core.catalog.InterceptorReach] for the calls it sees.
     *
     * @since 2.3.0
     */
    public val interceptors: List<CallInterceptor> = builder.interceptors.immutableList()

    /**
     * The foreign servers whose tools the application should connect. A catalog only lists them; connecting them is up
     * to the client the application runs.
     *
     * @since 2.3.0
     */
    public val servers: List<RemoteServer> = builder.servers.immutableList()

    override fun ValidationScope.validate() {
        if (!namespaceRule.matches(namespace)) {
            fail(::namespace, NAMESPACE_MESSAGE, ContributionViolationCodes.INVALID_NAME)
        }
        instructions?.let { text -> hasText(::instructions, text, ContributionLimits.MAX_DESCRIPTION_LENGTH) }
        isBounded(::tools, tools)
        isBounded(::resources, resources)
        isBounded(::templates, templates)
        isBounded(::prompts, prompts)
        isBounded(::interceptors, interceptors)
        isBounded(::servers, servers)
        validateNames()
    }

    /**
     * Shows the namespace and the size of the contribution.
     *
     * @return the contribution as text.
     * @since 2.3.0
     */
    override fun toString(): String = "Contribution($namespace, tools=${tools.size}, resources=${resources.size}, " +
        "templates=${templates.size}, prompts=${prompts.size}, servers=${servers.size})"

    private fun ValidationScope.validateNames() {
        unique(::tools, tools) { tool -> tool.definition.name }
        unique(::resources, resources) { resource -> resource.definition.uri }
        unique(::templates, templates) { template -> template.definition.uriTemplate }
        unique(::prompts, prompts) { prompt -> prompt.definition.name }
        unique(::servers, servers) { server -> server.name }
    }

    private fun ValidationScope.isBounded(property: KProperty<*>, entries: List<*>) {
        if (entries.size > ContributionLimits.MAX_ENTRIES) fail(property, TOO_MANY_MESSAGE, ViolationCode.TOO_MANY)
    }
}
