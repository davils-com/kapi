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

import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.catalog.CatalogLimits
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import com.davils.kore.core.identity.UuidV4
import kotlin.time.TimeSource

internal class PendingApprovals(
    private val limits: CatalogLimits,
    private val timeSource: TimeSource.WithComparableMarks,
) {
    private val guard: Guard = guard()

    private val pending: LinkedHashMap<String, PendingApproval> = LinkedHashMap()

    fun put(tool: BoundTool, call: ToolCall, clearance: Clearance.Granted?): String? {
        val now = timeSource.markNow()
        val id = UuidV4.random().toString()
        val added = PendingApproval(
            gate = tool.gate,
            call = call,
            expiry = now + limits.approvalTimeout,
            isGranted = clearance != null,
            approvedBy = clearance?.by,
        )
        val isAdded = guard.locked {
            pending.values.removeAll { waiting -> waiting.expiry <= now }
            val hasRoom = pending.size < limits.maxPendingApprovals && !isFullFor(call.context.caller)
            if (hasRoom) pending[id] = added
            hasRoom
        }
        return id.takeIf { isAdded }
    }

    private fun isFullFor(caller: Caller): Boolean {
        if (caller.principal == null) return false
        return pending.values.count { waiting -> waiting.isBy(caller) } >= limits.maxPendingApprovalsPerPrincipal
    }

    fun take(id: String): PendingApproval? {
        val found = guard.locked { pending.remove(id) }
        return found?.takeIf { waiting -> waiting.expiry > timeSource.markNow() }
    }
}
