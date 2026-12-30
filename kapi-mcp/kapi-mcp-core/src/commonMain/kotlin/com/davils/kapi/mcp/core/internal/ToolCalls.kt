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
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.core.catalog.CatalogSettings
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kore.core.failure.isolated
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

private const val KIND: String = "tool"

private const val OUTPUT_MISMATCH: String = "OutputMismatch"

private const val CANCELLED: String = "cancelled"

internal class ToolCalls(
    private val settings: CatalogSettings,
    private val execution: Execution,
    private val telemetry: CatalogTelemetry,
) {
    private val approvals: Approvals = Approvals(settings)

    private val own: List<BoundInterceptor> = settings.interceptors.map { found -> BoundInterceptor(found, null) }

    suspend fun call(
        tool: BoundTool,
        contributed: List<BoundInterceptor>,
        arguments: JsonObject,
        context: CallContext,
    ): CallOutcome<ToolReply> = telemetry.measured(KIND, tool.offer) {
        val resumption = Resumption.of(context)
        val call = ToolCall(
            name = tool.offer.name,
            definition = tool.offer.definition,
            arguments = arguments,
            context = resumption.context,
        )
        val trail = settings.audit?.let { audit -> AuditTrail(audit, telemetry, tool) }
        val run = ToolRun(tool, resumption, trail)
        val chain = InterceptorChain(own + contributed) { changed -> checked(run, changed) }
        val refusal = refusalOf(run, call)
        val outcome = refusal ?: chain.run(call)
        trail?.takeUnless { found -> found.isStarted }?.withheld(call, outcome)
        outcome
    }

    private fun refusalOf(run: ToolRun, call: ToolCall): CallOutcome<ToolReply>? {
        val isTooDeep = call.context.depth > ContributionLimits.MAX_CALL_DEPTH
        if (isTooDeep) return CallOutcome.Refused(Refusal.TooDeep)
        return problemOf(run.tool.input, call.arguments)
    }

    private suspend fun checked(run: ToolRun, call: ToolCall): CallOutcome<ToolReply> {
        val problem = problemOf(run.tool.input, call.arguments)
        return problem ?: cleared(run, call)
    }

    private suspend fun cleared(run: ToolRun, call: ToolCall): CallOutcome<ToolReply> =
        when (val clearance = approvals.clear(run.tool, call, run.resumption)) {
            is Clearance.Withheld -> clearance.outcome
            is Clearance.Granted -> audited(run, call, clearance)
        }

    private suspend fun audited(run: ToolRun, call: ToolCall, clearance: Clearance.Granted): CallOutcome<ToolReply> {
        val trail = run.trail ?: return executed(run.tool, call, clearance)
        val isRecorded = trail.starting(call, clearance.by)
        val refusal = CallOutcome.Unavailable(Unavailability.Unaudited).takeUnless { isRecorded }
        return refusal ?: recorded(trail = trail, tool = run.tool, call = call, clearance = clearance)
    }

    private suspend fun recorded(
        trail: AuditTrail,
        tool: BoundTool,
        call: ToolCall,
        clearance: Clearance.Granted,
    ): CallOutcome<ToolReply> {
        val started = settings.timeSource.markNow()
        var label = CANCELLED
        try {
            val outcome = executed(tool, call, clearance)
            label = labelOf(outcome)
            return outcome
        } finally {
            val duration = started.elapsedNow()
            withContext(NonCancellable) {
                trail.finished(call = call, approvedBy = clearance.by, outcome = label, duration = duration)
            }
        }
    }

    private suspend fun executed(
        tool: BoundTool,
        call: ToolCall,
        clearance: Clearance.Granted,
    ): CallOutcome<ToolReply> {
        val outcome = execution.run(tool.gate, call.context.caller) { tool.tool.handler(call) }
        val reply = (outcome as? CallOutcome.Answered)?.reply ?: return outcome
        return when (reply) {
            is ToolResult -> matched(tool.output, reply) ?: outcome
            is InputRequired -> continued(tool = tool, call = call, reply = reply, clearance = clearance)
        }
    }

    private fun continued(
        tool: BoundTool,
        call: ToolCall,
        reply: InputRequired,
        clearance: Clearance.Granted,
    ): CallOutcome<ToolReply> {
        val question = approvals.continued(tool = tool, call = call, reply = reply, clearance = clearance)
        return question?.let { found -> CallOutcome.Answered(found) }
            ?: CallOutcome.Unavailable(Unavailability.Overloaded)
    }

    private fun matched(check: SchemaCheck?, result: ToolResult): CallOutcome<ToolReply>? {
        if (check == null || result.isError) return null
        val problems = result.structured?.let { value -> problemsOf(check, value) }
        return CallOutcome.Failed(OUTPUT_MISMATCH).takeIf { problems == null || problems.isNotEmpty() }
    }

    private fun problemOf(check: SchemaCheck, value: JsonObject): CallOutcome<ToolReply>? {
        val problems = TOO_LARGE.takeUnless { JsonSize.isWithinLimits(value) } ?: problemsOf(check, value)
        return CallOutcome.Invalid(problems).takeIf { problems.isNotEmpty() }
    }

    private fun problemsOf(check: SchemaCheck, value: JsonObject): List<ArgumentProblem> =
        isolated { check.problemsOf(value) }.getOrDefault(UNCHECKED)

    private companion object {
        val TOO_LARGE: List<ArgumentProblem> =
            listOf(ArgumentProblem(pointer = "", message = "holds too many values or nests them too deeply"))

        val UNCHECKED: List<ArgumentProblem> =
            listOf(ArgumentProblem(pointer = "", message = "could not be checked"))
    }
}
