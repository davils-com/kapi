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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.naming.NameClaim
import com.davils.kapi.codegen.core.naming.NameTable
import com.davils.kapi.codegen.core.options.ToolSelection
import com.davils.kapi.codegen.core.tool.plan.ToolPlan
import com.davils.kapi.codegen.core.tool.plan.ToolSchema
import com.davils.kapi.codegen.core.tool.plan.ToolSet
import com.davils.kapi.spec.core.diagnostic.Location

internal class ToolPlanner(private val scope: PlanScope, private val selection: ToolSelection) {
    private val schemas: ToolSchemas = ToolSchemas(scope.document)
    private val assembly: ToolAssembly = ToolAssembly(scope, schemas)
    private val names: NameTable = NameTable(scope.findings, Keywords.TOOL)
    private val functions: NameTable = NameTable(scope.findings)

    fun plan(): ToolSet {
        val sites = ToolSites(scope.document, selection).offered()
        val tools = sites.mapNotNull(::planned)
        if (sites.isEmpty()) {
            scope.findings.warn(
                CodegenCodes.TOOL_OMITTED,
                "The document has no tool; mark an operation with ${Keywords.TOOL} or select more than the marked ones",
                scope.document.location,
            )
        }
        val described = tools.filter { tool -> tool.uri == null }
        val sent = described.flatMap { tool -> tool.input.definitions }.toSet()
        val outputs = described.mapNotNull { tool -> tool.answer.output }
        val answered = outputs.flatMap(ToolSchema::definitions).toSet()
        val isShared = sent.isNotEmpty() || answered.isNotEmpty()
        return ToolSet(tools, schemas.definitions(input = sent, output = answered).takeIf { isShared })
    }

    private fun planned(site: ToolSite): ToolPlan? {
        val problems = ToolProblems()
        val plan = assembly.planOf(site, site.mark ?: ToolMark(isOffered = true), problems)
        problems.all.forEach { [message, location] ->
            val text = "The operation ${site.name} cannot be a tool: ${message.take(1).lowercase()}${message.drop(1)}"
            report(site, text, location)
        }
        if (problems.all.isNotEmpty()) return null
        problems.warnings.forEach(scope.findings::add)
        claim(site, plan)
        return plan
    }

    private fun report(site: ToolSite, message: String, location: Location?) {
        val isMarked = site.mark != null
        if (isMarked) scope.findings.error(CodegenCodes.TOOL_UNSUPPORTED, message, location)
        if (!isMarked) scope.findings.warn(CodegenCodes.TOOL_OMITTED, message, location)
    }

    private fun claim(site: ToolSite, plan: ToolPlan) {
        val location = site.operation.location
        functions.claim(NameClaim(name = site.name, origin = "The operation ${site.name}", location = location))
        names.claim(NameClaim(name = plan.name, origin = "The tool of the operation ${site.name}", location = location))
    }
}
