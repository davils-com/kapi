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

package com.davils.kapi.mcp.core.catalog

import com.davils.kapi.mcp.core.approval.ApprovalDecision
import com.davils.kapi.mcp.core.approval.ApprovalGate
import com.davils.kapi.mcp.core.audit.AuditRecord
import com.davils.kapi.mcp.core.audit.AuditStage
import com.davils.kapi.mcp.core.audit.CallAudit
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.core.fixture.DELETE
import com.davils.kapi.mcp.core.fixture.FILES
import com.davils.kapi.mcp.core.fixture.READ
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.fixture.files
import com.davils.kapi.mcp.core.fixture.objectSchema
import com.davils.kapi.mcp.core.fixture.text
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.telemetry.CatalogEvent
import com.davils.kapi.mcp.core.telemetry.CatalogTopics
import com.davils.kollect.core.meterRegistry
import com.davils.kollect.core.snapshot.SumPoint
import com.davils.konfetti.core.eventBus
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val DONE: String = "done"
private const val SECRET: String = "s3cret"
private const val EVENTS: Int = 6

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogRecordTest : FunSpec({
    test("the audit gets a record before a tool runs and one after it") {
        val time = TestTimeSource()
        val records = mutableListOf<AuditRecord>()
        val contribution = files {
            records.map { record -> record.stage } shouldContainExactly listOf(AuditStage.Starting)
            time += 3.milliseconds
            ToolResult.failure(DONE)
        }
        val catalog = catalogOf(contribution) {
            timeSource = time
            audit = CallAudit { record -> records += record }
            approvalGate = ApprovalGate { ApprovalDecision.Approved("grace") }
        }

        catalog.call(DELETE, arguments("key" to SECRET)).text() shouldBe DONE
        records.map { record -> record.callId }.distinct().size shouldBe 1
        val finished = records.last()
        listOf(finished.stage, finished.approvedBy, finished.outcome, finished.duration) shouldContainExactly
            listOf(AuditStage.Finished, "grace", "tool_error", 3.milliseconds)
        finished.arguments shouldBe arguments("key" to SECRET)
        finished.toString() shouldNotContain SECRET
        "${records.first()}" shouldEndWith "approvedBy=\"grace\", outcome=none, duration=none)"
    }

    test("a tool never runs without its record") {
        val calls = mutableListOf<String>()
        val catalog = catalogOf(
            files {
                calls += READ
                ToolResult.text(DONE)
            },
        ) { audit = CallAudit { error("the disk is full") } }

        catalog.call(READ, arguments()) shouldBe CallOutcome.Unavailable(Unavailability.Unaudited)
        calls.shouldBeEmpty()
    }

    test("a call that never reached its tool is recorded as withheld") {
        val records = mutableListOf<AuditRecord>()
        val catalog = catalogOf(files()) { audit = CallAudit { record -> records += record } }

        catalog.call(DELETE, arguments()) shouldBe CallOutcome.Refused(Refusal.NoApprover)
        records.map { record -> record.stage to record.outcome } shouldContainExactly
            listOf(AuditStage.Withheld to "refused")
        "${records.single()}" shouldContain "approvedBy=none, outcome=refused"
    }

    test("a cancelled call and a removed tool are recorded to their end") {
        runTest {
            val records = mutableListOf<AuditRecord>()
            val catalog = catalogOf(files { awaitCancellation() }) { audit = CallAudit { record -> records += record } }
            val cancelled = launch { catalog.call(READ, arguments()) }
            runCurrent()
            cancelled.cancelAndJoin()
            val removed = async { catalog.call(READ, arguments()) }
            runCurrent()
            catalog.remove(setOf(FILES))
            removed.await()

            records.mapNotNull { record -> record.outcome } shouldContainExactly listOf("cancelled", "unavailable")
        }
    }

    test("counts calls by how they ended and measures them") {
        val registry = meterRegistry()
        val replies = listOf(
            ToolResult.text(DONE),
            ToolResult.failure(DONE),
            InputRequired(listOf(InputRequest.Form(key = "name", message = "Who?", schema = objectSchema()))),
        )
        val remaining = replies.toMutableList()
        val catalog = catalogOf(files { remaining.removeFirst() }) { meters(registry) }
        repeat(replies.size) { catalog.call(READ, arguments()) }
        catalog.call(DELETE, arguments())
        catalog.call("files_$SECRET", arguments())

        val families = registry.snapshot().families.associateBy { family -> family.descriptor.name.value }
        val counts = families.getValue("kapi.mcp.calls").points.map { point ->
            point.labels.values.joinToString("/") + "=" + (point as SumPoint).value
        }

        counts.sorted() shouldContainExactly listOf(
            "tool/files_delete/refused=1.0",
            "tool/files_read/answered=1.0",
            "tool/files_read/input_required=1.0",
            "tool/files_read/tool_error=1.0",
        )
        families.getValue("kapi.mcp.call.duration").points.size shouldBe 2
    }

    test("publishes what happens") {
        val scope = CoroutineScope(SupervisorJob())
        try {
            val bus = eventBus(scope)
            val received = Channel<CatalogEvent>(Channel.UNLIMITED)
            bus.declare(CatalogTopics.EVENTS)
            bus[CatalogTopics.EVENTS].consume("test") { handle { envelope -> received.send(envelope.payload) } }
            val catalog = catalogOf(files { error(SECRET) }) {
                events(bus)
                audit = CallAudit { record -> check(record.stage != AuditStage.Finished) }
            }
            catalog.call(READ, arguments())
            catalog.replace(files())
            catalog.remove(setOf(FILES))
            val seen = withTimeout(5.seconds) { List(EVENTS) { nameOf(received.receive()) } }

            seen shouldContainExactly listOf(
                "Added(files, isReplacement=false)",
                "AuditFailed(files_read, IllegalStateException)",
                "Failed(files_read, files, IllegalStateException)",
                "Called(tool, files_read, files, failed)",
                "Added(files, isReplacement=true)",
                "Removed(files)",
            )
        } finally {
            scope.cancel()
        }
    }
})

private fun nameOf(event: CatalogEvent): String = when (event) {
    is CatalogEvent.Called -> "$event".substringBeforeLast(", ") + ")"

    is CatalogEvent.Added,
    is CatalogEvent.Removed,
    is CatalogEvent.Failed,
    is CatalogEvent.AuditFailed,
    -> "$event"
}
