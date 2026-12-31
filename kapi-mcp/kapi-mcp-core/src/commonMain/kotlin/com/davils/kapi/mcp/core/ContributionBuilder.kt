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
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.prompt.PromptBuilder
import com.davils.kapi.mcp.core.remote.RemoteServer
import com.davils.kapi.mcp.core.remote.RemoteServerBuilder
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceBuilder
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.core.resource.TemplateBuilder
import com.davils.kapi.mcp.core.tool.Tool
import com.davils.kapi.mcp.core.tool.ToolBuilder
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares a [Contribution]; see [contribution].
 *
 * A name that is declared twice is a violation, never an overwrite. A builder is not thread-safe; the contribution it
 * builds is.
 *
 * @property namespace see [Contribution.namespace].
 * @since 2.3.0
 */
@DavilsDsl
public class ContributionBuilder internal constructor(public val namespace: String) :
    ValidatingBuilder<Contribution>() {
    override val subject: String get() = "contribution"

    internal val tools: MutableList<Tool> = mutableListOf()

    internal val resources: MutableList<Resource> = mutableListOf()

    internal val templates: MutableList<ResourceTemplate> = mutableListOf()

    internal val prompts: MutableList<Prompt> = mutableListOf()

    internal val interceptors: MutableList<CallInterceptor> = mutableListOf()

    internal val servers: MutableList<RemoteServer> = mutableListOf()

    /**
     * See [Contribution.instructions].
     *
     * @since 2.3.0
     */
    public var instructions: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [Contribution.hasTrustedHints]; `true` by default.
     *
     * @since 2.3.0
     */
    public var hasTrustedHints: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Declares a tool.
     *
     * @param name see [com.davils.kapi.mcp.core.tool.ToolDefinition.name].
     * @param block the declaration, which must set a handler.
     * @since 2.3.0
     */
    public fun tool(name: String, block: ToolBuilder.() -> Unit) {
        collect(target = tools, builder = ToolBuilder(name), property = Contribution::tools, block = block)
    }

    /**
     * Adds a tool that was made with [com.davils.kapi.mcp.core.tool.tool], such as a generated one.
     *
     * @param tool the tool.
     * @since 2.3.0
     */
    public fun tool(tool: Tool) {
        checkOpen()
        tools += tool
    }

    /**
     * Declares a resource with a fixed URI.
     *
     * @param uri see [com.davils.kapi.mcp.core.resource.ResourceDefinition.uri].
     * @param name see [com.davils.kapi.mcp.core.resource.ResourceDefinition.name].
     * @param block the declaration, which must set a reader.
     * @since 2.3.0
     */
    public fun resource(uri: String, name: String, block: ResourceBuilder.() -> Unit) {
        val builder = ResourceBuilder(uri, name)
        collect(target = resources, builder = builder, property = Contribution::resources, block = block)
    }

    /**
     * Adds a resource that is there already, such as one [com.davils.kapi.mcp.core.resource.resource] made.
     *
     * @param resource the resource.
     * @since 2.3.0
     */
    public fun resource(resource: Resource) {
        checkOpen()
        resources += resource
    }

    /**
     * Declares a template of resources.
     *
     * @param uriTemplate see [com.davils.kapi.mcp.core.resource.TemplateDefinition.uriTemplate].
     * @param name see [com.davils.kapi.mcp.core.resource.TemplateDefinition.name].
     * @param block the declaration, which must set a reader.
     * @since 2.3.0
     */
    public fun template(uriTemplate: String, name: String, block: TemplateBuilder.() -> Unit) {
        val builder = TemplateBuilder(uriTemplate, name)
        collect(target = templates, builder = builder, property = Contribution::templates, block = block)
    }

    /**
     * Adds a template that is there already, such as one [com.davils.kapi.mcp.core.resource.resourceTemplate] made.
     *
     * @param template the template.
     * @since 2.3.0
     */
    public fun template(template: ResourceTemplate) {
        checkOpen()
        templates += template
    }

    /**
     * Declares a prompt.
     *
     * @param name see [com.davils.kapi.mcp.core.prompt.PromptDefinition.name].
     * @param block the declaration, which must set a renderer.
     * @since 2.3.0
     */
    public fun prompt(name: String, block: PromptBuilder.() -> Unit) {
        collect(target = prompts, builder = PromptBuilder(name), property = Contribution::prompts, block = block)
    }

    /**
     * Adds a prompt that is there already, such as one [com.davils.kapi.mcp.core.prompt.prompt] made.
     *
     * @param prompt the prompt.
     * @since 2.3.0
     */
    public fun prompt(prompt: Prompt) {
        checkOpen()
        prompts += prompt
    }

    /**
     * Declares a foreign server the application should connect.
     *
     * @param name see [RemoteServer.name].
     * @param block the declaration, which must set how the server is reached.
     * @since 2.3.0
     */
    public fun server(name: String, block: RemoteServerBuilder.() -> Unit) {
        collect(target = servers, builder = RemoteServerBuilder(name), property = Contribution::servers, block = block)
    }

    /**
     * Adds a server elsewhere.
     *
     * @param server the server.
     * @since 2.3.0
     */
    public fun server(server: RemoteServer) {
        checkOpen()
        servers += server
    }

    /**
     * Lets [interceptor] take part in calls of tools.
     *
     * @param interceptor the interceptor.
     * @since 2.3.0
     */
    public fun intercept(interceptor: CallInterceptor) {
        checkOpen()
        interceptors += interceptor
    }

    override fun assemble(): Contribution = Contribution(this)
}
