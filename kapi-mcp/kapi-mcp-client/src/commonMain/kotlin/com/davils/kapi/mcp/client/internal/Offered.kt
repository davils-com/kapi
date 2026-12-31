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

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.ContributionBuilder
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.resource.Resource
import com.davils.kapi.mcp.core.resource.ResourceTemplate
import com.davils.kapi.mcp.core.tool.Tool

internal data class Offered(
    val instructions: String?,
    val tools: List<Tool> = emptyList(),
    val resources: List<Resource> = emptyList(),
    val templates: List<ResourceTemplate> = emptyList(),
    val prompts: List<Prompt> = emptyList(),
) {
    fun toContribution(
        namespace: String,
        isTrusted: Boolean,
        configure: ContributionBuilder.() -> Unit,
    ): Contribution = contribution(namespace) {
        instructions = this@Offered.instructions
        hasTrustedHints = isTrusted
        this@Offered.tools.forEach(::tool)
        this@Offered.resources.forEach(::resource)
        this@Offered.templates.forEach(::template)
        this@Offered.prompts.forEach(::prompt)
        configure()
    }
}
