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

import com.davils.kapi.mcp.core.approval.ApprovalDecision
import com.davils.kapi.mcp.core.approval.ApprovalGate
import com.davils.kapi.mcp.core.approval.ApprovalRequest
import com.davils.kapi.mcp.core.approval.ApprovalRequirement
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Places
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.core.catalog.CatalogSettings
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kore.core.Limits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.identity.UuidV4
import com.davils.kore.core.text.SafeText
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val SHOWN_ARGUMENTS: Int = 900

private const val UNSHOWN: String = "The arguments are too long to show them to a person"

internal class Approvals(private val settings: CatalogSettings) {
    private val limits = settings.limits

    private val pending: PendingApprovals = PendingApprovals(limits, settings.timeSource)

    private val waiting: Places =
        Places(total = limits.maxPendingApprovals, perPrincipal = limits.maxPendingApprovalsPerPrincipal)

    suspend fun clear(tool: BoundTool, call: ToolCall, resumption: Resumption): Clearance {
        val requirement = isolated { settings.approvalPolicy.requirementOf(tool.offer, call.context.caller) }
        val demanded = requirement.getOrDefault(ApprovalRequirement.Forbidden)
        val isRaised = demanded == ApprovalRequirement.None && tool.offer.definition.isApprovalRequired
        return when (ApprovalRequirement.Required.takeIf { isRaised } ?: demanded) {
            ApprovalRequirement.None -> Clearance.Granted(by = null, isApproved = false)
            ApprovalRequirement.Forbidden -> refused(Refusal.Forbidden)
            ApprovalRequirement.Required -> required(tool, call, resumption)
        }
    }

    fun continued(tool: BoundTool, call: ToolCall, reply: InputRequired, clearance: Clearance.Granted): InputRequired? {
        if (!clearance.isApproved) return Resumption.wrapped(reply, approvalId = null)
        return pending.put(tool, call, clearance)?.let { id -> Resumption.wrapped(reply, id) }
    }

    private suspend fun required(tool: BoundTool, call: ToolCall, resumption: Resumption): Clearance {
        val id = resumption.approvalId ?: return asked(tool, call)
        val found = pending.take(id)?.takeIf { waiting -> waiting.isFor(tool, call) }
        return resumed(found, resumption.confirmation)
    }

    private fun resumed(waiting: PendingApproval?, confirmation: InputAnswer?): Clearance {
        if (waiting == null) return refused(Refusal.ApprovalExpired)
        val isApproved = waiting.isGranted || confirmation is InputAnswer.Accepted
        val granted = Clearance.Granted(by = waiting.approvedBy, isApproved = true)
        return granted.takeIf { isApproved } ?: refused(Refusal.NotApproved)
    }

    private suspend fun asked(tool: BoundTool, call: ToolCall): Clearance {
        val approver = settings.approvalGate ?: return refused(Refusal.NoApprover)
        return overloaded().takeUnless { waiting.take(call.context.caller.principal) } ?: decided(approver, tool, call)
    }

    private suspend fun decided(approver: ApprovalGate, tool: BoundTool, call: ToolCall): Clearance {
        try {
            return when (val outcome = decisionOf(approver, tool, call)) {
                is CallOutcome.Answered -> clearanceOf(outcome.reply, tool, call)

                is CallOutcome.Unknown,
                is CallOutcome.Invalid,
                is CallOutcome.Refused,
                is CallOutcome.Unavailable,
                is CallOutcome.TimedOut,
                is CallOutcome.Failed,
                -> Clearance.Withheld(outcome)
            }
        } finally {
            waiting.leave(call.context.caller.principal)
        }
    }

    private suspend fun decisionOf(
        approver: ApprovalGate,
        tool: BoundTool,
        call: ToolCall,
    ): CallOutcome<ApprovalDecision> = tool.gate.unlessWithdrawn {
        val decided = attempted {
            withTimeoutOrNull(limits.approvalTimeout) { approver.decide(requestOf(tool, call)) }
        }
        decided.fold(
            onSuccess = { decision ->
                decision?.let { found -> CallOutcome.Answered(found) } ?: CallOutcome.Refused(Refusal.ApprovalExpired)
            },
            onFailure = { failure -> CallOutcome.Failed(typeOf(failure)) },
        )
    }

    private fun clearanceOf(decision: ApprovalDecision, tool: BoundTool, call: ToolCall): Clearance = when (decision) {
        is ApprovalDecision.Approved -> Clearance.Granted(by = decision.by, isApproved = true)
        is ApprovalDecision.Rejected -> refused(Refusal.NotApproved, decision.reason)
        is ApprovalDecision.AskCaller -> confirmation(tool, call)
    }

    private fun confirmation(tool: BoundTool, call: ToolCall): Clearance {
        val shown = SafeText.text(call.arguments.toString(), Limits.MAX_MESSAGE_LENGTH)
        if (shown.length > SHOWN_ARGUMENTS) return refused(Refusal.NotApproved, UNSHOWN)
        return pending.put(tool, call, clearance = null)?.let { id -> questioned(call, id, shown) } ?: overloaded()
    }

    private fun questioned(call: ToolCall, id: String, shown: String): Clearance {
        val question = InputRequest.Form(
            key = Resumption.CONFIRMATION_KEY,
            message = "Allow the tool ${call.name} to run with these arguments? $shown",
            schema = NO_FIELDS,
        )
        val reply = Resumption.wrapped(InputRequired(listOf(question)), id)
        return Clearance.Withheld(CallOutcome.Answered(reply))
    }

    private fun requestOf(tool: BoundTool, call: ToolCall): ApprovalRequest = ApprovalRequest(
        id = UuidV4.random().toString(),
        tool = tool.offer,
        arguments = call.arguments,
        caller = call.context.caller,
        timeout = limits.approvalTimeout,
    )

    private fun refused(refusal: Refusal, reason: String? = null): Clearance =
        Clearance.Withheld(CallOutcome.Refused(refusal, reason))

    private fun overloaded(): Clearance = Clearance.Withheld(CallOutcome.Unavailable(Unavailability.Overloaded))

    private companion object {
        val NO_FIELDS: JsonObject = JsonObject(
            mapOf("type" to JsonPrimitive("object"), "properties" to JsonSize.EMPTY),
        )
    }
}
