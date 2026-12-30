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

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.prompt.PromptDefinition
import com.davils.kapi.mcp.core.remote.RemoteServer
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceDefinition
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.core.resource.TemplateDefinition

internal class Registration(val contribution: Contribution, val gate: CallGate, val tools: List<BoundTool>) {
    val namespace: String = contribution.namespace

    val resources: List<Bound<ResourceDefinition, Resource>> = contribution.resources.map { resource ->
        Bound(offerOf(resource.definition.uri, resource.definition), resource, gate)
    }

    val templates: List<Bound<TemplateDefinition, ResourceTemplate>> = contribution.templates.map { template ->
        Bound(offerOf(template.definition.uriTemplate, template.definition), template, gate)
    }

    val servers: List<Offer<RemoteServer>> = contribution.servers.map { server ->
        offerOf("$namespace/${server.name}", server)
    }

    val interceptors: List<BoundInterceptor> = contribution.interceptors.map { interceptor ->
        BoundInterceptor(interceptor, gate)
    }

    fun prompts(nameOf: (String) -> String): List<Bound<PromptDefinition, Prompt>> =
        contribution.prompts.map { prompt ->
            Bound(offerOf(nameOf(prompt.definition.name), prompt.definition), prompt, gate)
        }

    private fun <D : Any> offerOf(name: String, definition: D): Offer<D> = Offer(
        name = name,
        namespace = namespace,
        definition = definition,
        hasTrustedHints = contribution.hasTrustedHints,
    )
}
