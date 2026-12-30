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

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.call.ArgumentProblem
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.completion.CompletionRequest
import com.davils.kapi.mcp.core.prompt.Prompt
import com.davils.kapi.mcp.core.prompt.PromptDefinition
import com.davils.kapi.mcp.core.prompt.PromptRequest
import com.davils.kapi.mcp.core.reply.PromptReply
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.resource.ResourceRequest
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.orderedCopy

@OptIn(DavilsInternal::class)
internal class Lookups(private val execution: Execution, private val telemetry: CatalogTelemetry) {
    suspend fun read(target: ResourceTarget, uri: String, context: CallContext): CallOutcome<ResourceReply> =
        telemetry.measured("resource", target.offer) {
            val request = ResourceRequest(uri = uri, variables = target.variables, context = context)
            val outcome = tooDeep(context) ?: execution.run(target.gate, context.caller) { target.reader(request) }
            val isMissing = (outcome as? CallOutcome.Answered)?.reply == ResourceMissing
            CallOutcome.Unknown.takeIf { isMissing } ?: outcome
        }

    suspend fun render(
        prompt: Bound<PromptDefinition, Prompt>,
        arguments: Map<String, String>,
        context: CallContext,
    ): CallOutcome<PromptReply> = telemetry.measured("prompt", prompt.offer) {
        val request = PromptRequest(
            name = prompt.offer.name,
            arguments = arguments.orderedCopy(),
            context = context,
        )
        val refusal = tooDeep(context) ?: invalid(prompt.offer.definition, arguments)
        refusal ?: execution.run(prompt.gate, context.caller) { prompt.item.renderer(request) }
    }

    suspend fun complete(
        source: CompletionSource,
        query: CompletionQuery,
        context: CallContext,
    ): CallOutcome<Completion> = telemetry.measured("completion", source.offer) {
        val refusal = undeclared(source, query) ?: tooDeep(context)
        refusal ?: suggested(source, query, context)
    }

    private suspend fun suggested(
        source: CompletionSource,
        query: CompletionQuery,
        context: CallContext,
    ): CallOutcome<Completion> {
        val completer = source.completer ?: return CallOutcome.Answered(Completion.NONE)
        val request = CompletionRequest(
            argument = query.argument,
            value = query.value,
            resolved = query.resolved,
            context = context,
        )
        return execution.run(source.gate, context.caller) { completer.complete(request) }
    }

    private fun tooDeep(context: CallContext): CallOutcome<Nothing>? =
        CallOutcome.Refused(Refusal.TooDeep).takeIf { context.depth > ContributionLimits.MAX_CALL_DEPTH }

    private fun undeclared(source: CompletionSource, query: CompletionQuery): CallOutcome<Nothing>? {
        val problem = ArgumentProblem(pointer = "", message = "is no argument that can be completed")
        return CallOutcome.Invalid(listOf(problem)).takeIf { query.argument !in source.arguments }
    }

    private fun invalid(definition: PromptDefinition, arguments: Map<String, String>): CallOutcome<Nothing>? {
        val names = definition.arguments.mapTo(mutableSetOf()) { argument -> argument.name }
        val required = definition.arguments.filter { argument -> argument.isRequired }
        val missing = required.map { argument -> argument.name } - arguments.keys
        val problems = missing.map { name -> problemOf(name = name, message = "is required") } +
            (arguments.keys - names).map { name -> problemOf(name = name, message = "is not declared") }
        return CallOutcome.Invalid(problems).takeIf { problems.isNotEmpty() }
    }

    private fun problemOf(name: String, message: String): ArgumentProblem {
        val escaped = name.replace(oldValue = "~", newValue = "~0")
        return ArgumentProblem(pointer = "/" + escaped.replace(oldValue = "/", newValue = "~1"), message = message)
    }
}
