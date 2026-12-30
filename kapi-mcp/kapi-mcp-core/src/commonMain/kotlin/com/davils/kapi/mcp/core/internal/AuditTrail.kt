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

import com.davils.kapi.mcp.core.audit.AuditRecord
import com.davils.kapi.mcp.core.audit.AuditStage
import com.davils.kapi.mcp.core.audit.CallAudit
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.identity.UuidV4
import kotlin.time.Duration

internal class AuditTrail(
    private val audit: CallAudit,
    private val telemetry: CatalogTelemetry,
    private val tool: BoundTool,
) {
    private val callId: String = UuidV4.random().toString()

    var isStarted: Boolean = false
        private set

    suspend fun withheld(call: ToolCall, outcome: CallOutcome<*>) {
        val _ = write(record(AuditStage.Withheld, call, outcome = labelOf(outcome)))
    }

    suspend fun starting(call: ToolCall, approvedBy: String?): Boolean {
        isStarted = true
        val written = write(record(AuditStage.Starting, call, approvedBy))
        return written.isSuccess
    }

    suspend fun finished(call: ToolCall, approvedBy: String?, outcome: String, duration: Duration) {
        val record = record(
            stage = AuditStage.Finished,
            call = call,
            approvedBy = approvedBy,
            outcome = outcome,
            duration = duration,
        )
        val _ = write(record)
    }

    private suspend fun write(record: AuditRecord): Result<Unit> {
        val written = attempted { audit.write(record) }
        written.exceptionOrNull()?.let { failure -> telemetry.auditFailed(record.tool.name, failure) }
        return written
    }

    private fun record(
        stage: AuditStage,
        call: ToolCall,
        approvedBy: String? = null,
        outcome: String? = null,
        duration: Duration? = null,
    ): AuditRecord = AuditRecord(
        callId = callId,
        stage = stage,
        tool = tool.offer,
        arguments = call.arguments,
        caller = call.context.caller,
        approvedBy = approvedBy,
        outcome = outcome,
        duration = duration,
    )
}
