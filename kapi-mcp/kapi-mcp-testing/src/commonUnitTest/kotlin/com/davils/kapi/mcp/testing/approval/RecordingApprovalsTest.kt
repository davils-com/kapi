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

package com.davils.kapi.mcp.testing.approval

import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.testing.fixture.APPROVER
import com.davils.kapi.mcp.testing.fixture.WRITE
import com.davils.kapi.mcp.testing.fixture.WRITTEN
import com.davils.kapi.mcp.testing.fixture.catalogOf
import com.davils.kapi.mcp.testing.fixture.given
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class RecordingApprovalsTest : FunSpec({
    test("a gate approves and remembers what it was asked") {
        val gate = RecordingApprovals.approving(APPROVER)
        val catalog = catalogOf { approvalGate = gate }

        catalog.call(WRITE, given) shouldBe CallOutcome.Answered(ToolResult.text(WRITTEN))
        val request = gate.requests.single()
        request.tool.name shouldBe WRITE
        request.arguments shouldBe given
        gate.toString() shouldBe "RecordingApprovals(1 requests)"
        gate.clear()
        gate.requests shouldBe emptyList()
    }

    test("a gate rejects, asks the caller or does what the test says") {
        val rejecting = catalogOf { approvalGate = RecordingApprovals.rejecting("not today") }
        rejecting.call(WRITE, given) shouldBe CallOutcome.Refused(Refusal.NotApproved, "not today")

        val silent = catalogOf { approvalGate = RecordingApprovals.rejecting() }
        silent.call(WRITE, given) shouldBe CallOutcome.Refused(Refusal.NotApproved)

        val asking = catalogOf { approvalGate = RecordingApprovals.askingCaller() }
        val answered = asking.call(WRITE, given).shouldBeInstanceOf<CallOutcome.Answered<*>>()
        answered.reply.shouldBeInstanceOf<InputRequired>()

        val broken = catalogOf { approvalGate = RecordingApprovals { error("the dialog is gone") } }
        broken.call(WRITE, given) shouldBe CallOutcome.Failed("IllegalStateException")
    }
})
