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
import com.davils.kapi.mcp.core.catalog.CatalogRefusal
import com.davils.kapi.mcp.core.catalog.CatalogSettings
import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.mcp.core.tool.Tool
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject

private const val COMPILER_FAILED: String = "the schema compiler failed"

internal class Binder(private val schemas: SchemaCompiler, private val settings: CatalogSettings) {
    fun bind(contribution: Contribution): Outcome<Registration, CatalogRefusal> {
        val gate = CallGate()
        val tools = mutableListOf<BoundTool>()
        val refusal = contribution.tools.firstNotNullOfOrNull { tool ->
            when (val bound = bind(contribution, tool, gate)) {
                is Outcome.Failure -> bound.failure
                is Outcome.Success -> null.also { tools += bound.value }
            }
        }
        return refusal?.let { found -> Outcome.Failure(found) }
            ?: Outcome.Success(Registration(contribution, gate, tools))
    }

    private fun bind(contribution: Contribution, tool: Tool, gate: CallGate): Outcome<BoundTool, CatalogRefusal> {
        val definition = tool.definition
        val input = compiled(definition.input)
        val output = definition.output?.let(::compiled)
        val failed = listOfNotNull(input, output).firstNotNullOfOrNull { check -> check as? Outcome.Failure }
        if (failed != null) {
            return Outcome.Failure(CatalogRefusal.SchemaRefused(tool = definition.name, reason = failed.failure))
        }
        val offer = Offer(
            name = settings.naming.nameOf(namespace = contribution.namespace, name = definition.name),
            namespace = contribution.namespace,
            definition = definition,
            hasTrustedHints = contribution.hasTrustedHints,
        )
        return Outcome.Success(
            BoundTool(
                offer = offer,
                tool = tool,
                gate = gate,
                input = checkOf(input),
                output = output?.let(::checkOf),
            ),
        )
    }

    private fun compiled(schema: JsonObject): Outcome<SchemaCheck, String> =
        isolated { schemas.compile(schema) }.getOrElse { Outcome.Failure(COMPILER_FAILED) }

    private fun checkOf(outcome: Outcome<SchemaCheck, String>): SchemaCheck = when (outcome) {
        is Outcome.Success -> outcome.value
        is Outcome.Failure -> error(outcome.failure)
    }
}
