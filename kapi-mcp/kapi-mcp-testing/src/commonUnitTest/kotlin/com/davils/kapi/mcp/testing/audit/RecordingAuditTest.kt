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

package com.davils.kapi.mcp.testing.audit

import com.davils.kapi.mcp.core.audit.AuditStage
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.testing.approval.RecordingApprovals
import com.davils.kapi.mcp.testing.fixture.APPROVER
import com.davils.kapi.mcp.testing.fixture.WRITE
import com.davils.kapi.mcp.testing.fixture.catalogOf
import com.davils.kapi.mcp.testing.fixture.given
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class RecordingAuditTest : FunSpec({
    test("an audit remembers every stage of a call and who approved it") {
        val audit = RecordingAudit()
        val catalog = catalogOf {
            this.audit = audit
            approvalGate = RecordingApprovals.approving(APPROVER)
        }

        catalog.call(WRITE, given)
        audit.stagesOf(WRITE) shouldBe listOf(AuditStage.Starting, AuditStage.Finished)
        audit.stagesOf("other") shouldBe emptyList()
        audit.records.map { record -> record.approvedBy } shouldBe listOf(APPROVER, APPROVER)
        audit.toString() shouldBe "RecordingAudit(2 records)"
        audit.clear()
        audit.records shouldBe emptyList()
    }

    test("an audit that cannot write keeps the tool from running") {
        val catalog = catalogOf {
            audit = RecordingAudit { error("the disk is full") }
            approvalGate = RecordingApprovals.approving()
        }

        catalog.call(WRITE, given) shouldBe CallOutcome.Unavailable(Unavailability.Unaudited)
    }
})
