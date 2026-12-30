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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.catalog.CatalogNaming
import com.davils.kapi.mcp.core.catalog.CatalogSnapshot
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.core.catalog.InterceptorReach
import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.prompt.PromptDefinition
import com.davils.kapi.mcp.core.remote.RemoteServer
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceDefinition
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.core.resource.TemplateDefinition
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.collection.orderedCopy

internal class CatalogState(
    registrations: List<Registration>,
    naming: CatalogNaming,
    val isClosed: Boolean = false,
) {
    val registrations: List<Registration> = registrations.sortedBy(Registration::namespace)

    val tools: List<BoundTool> = this.registrations
        .flatMap(Registration::tools)
        .sortedBy { tool -> tool.offer.name }

    val resources: List<Bound<ResourceDefinition, Resource>> = sorted(Registration::resources)

    val templates: List<Bound<TemplateDefinition, ResourceTemplate>> = sorted(Registration::templates)

    val prompts: List<Bound<PromptDefinition, Prompt>> = sorted { registration ->
        registration.prompts { name -> naming.nameOf(registration.namespace, name) }
    }

    val snapshot: CatalogSnapshot = CatalogSnapshot(
        tools = tools.map(BoundTool::offer).immutableList(),
        resources = resources.map(Bound<ResourceDefinition, Resource>::offer).immutableList(),
        templates = templates.map(Bound<TemplateDefinition, ResourceTemplate>::offer).immutableList(),
        prompts = prompts.map(Bound<PromptDefinition, Prompt>::offer).immutableList(),
        servers = serversOf(this.registrations).immutableList(),
        instructions = instructionsOf(this.registrations),
    )

    private val toolsByName: OrderedMap<String, BoundTool> = OrderedMap()

    private val resourcesByUri: OrderedMap<String, Bound<ResourceDefinition, Resource>> = OrderedMap()

    private val templatesByText: OrderedMap<String, Bound<TemplateDefinition, ResourceTemplate>> = OrderedMap()

    private val promptsByName: OrderedMap<String, Bound<PromptDefinition, Prompt>> = OrderedMap()

    init {
        tools.forEach { tool -> toolsByName[tool.offer.name] = tool }
        resources.forEach { resource -> resourcesByUri[resource.offer.name] = resource }
        templates.forEach { template -> templatesByText[template.offer.name] = template }
        prompts.forEach { prompt -> promptsByName[prompt.offer.name] = prompt }
    }

    fun tool(name: String): BoundTool? = toolsByName[name]

    fun prompt(name: String): Bound<PromptDefinition, Prompt>? = promptsByName[name]

    fun fixed(uri: String): Bound<ResourceDefinition, Resource>? = resourcesByUri[uri]

    fun resource(uri: String, isVisible: (Offer<*>) -> Boolean): ResourceTarget? {
        val fixed = fixed(uri)?.takeIf { found -> isVisible(found.offer) }
        if (fixed == null) return templates.firstNotNullOfOrNull { template -> matched(template, uri, isVisible) }
        return ResourceTarget(
            offer = fixed.offer,
            gate = fixed.gate,
            variables = emptyMap(),
            reader = fixed.item.reader,
        )
    }

    fun completable(target: CompletionTarget): CompletionSource? = when (target) {
        is CompletionTarget.Prompt -> promptsByName[target.name]?.let(::argumentsOf)
        is CompletionTarget.Template -> templatesByText[target.uriTemplate]?.let(::variablesOf)
    }

    fun interceptorsOf(tool: BoundTool, reach: InterceptorReach): List<BoundInterceptor> {
        val [own, others] = registrations.partition { registration -> registration.namespace == tool.offer.namespace }
        val watching = others.takeIf { reach == InterceptorReach.All }.orEmpty()
        return (watching + own).flatMap(Registration::interceptors)
    }

    private fun argumentsOf(prompt: Bound<PromptDefinition, Prompt>): CompletionSource {
        val arguments = prompt.offer.definition.arguments
        return CompletionSource(
            offer = prompt.offer,
            gate = prompt.gate,
            arguments = arguments.mapTo(mutableSetOf()) { argument -> argument.name },
            completer = prompt.item.completer,
        )
    }

    private fun variablesOf(template: Bound<TemplateDefinition, ResourceTemplate>): CompletionSource {
        val definition = template.offer.definition
        return CompletionSource(
            offer = template.offer,
            gate = template.gate,
            arguments = definition.variables.toSet(),
            completer = template.item.completer,
        )
    }

    private fun matched(
        template: Bound<TemplateDefinition, ResourceTemplate>,
        uri: String,
        isVisible: (Offer<*>) -> Boolean,
    ): ResourceTarget? {
        val pattern = template.offer.definition.pattern
        val variables = pattern?.match(uri)?.takeIf { isVisible(template.offer) } ?: return null
        return ResourceTarget(
            offer = template.offer,
            gate = template.gate,
            variables = variables.orderedCopy(),
            reader = template.item.reader,
        )
    }

    private fun <D : Any, T : Any> sorted(entries: (Registration) -> List<Bound<D, T>>): List<Bound<D, T>> =
        registrations.flatMap(entries).sortedBy { entry -> entry.offer.name }

    private companion object {
        fun serversOf(registrations: List<Registration>): List<Offer<RemoteServer>> =
            registrations.flatMap(Registration::servers).sortedBy(Offer<*>::name)

        fun instructionsOf(registrations: List<Registration>): Map<String, String> {
            val found = LinkedHashMap<String, String>()
            registrations.forEach { registration ->
                registration.contribution.instructions?.let { text -> found[registration.namespace] = text }
            }
            return found.orderedCopy()
        }
    }
}
