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

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.approval.ApprovalPolicy
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.ProgressSink
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.fixture.FILES
import com.davils.kapi.mcp.core.fixture.READ
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.fixture.files
import com.davils.kapi.mcp.core.fixture.invalid
import com.davils.kapi.mcp.core.fixture.objectSchema
import com.davils.kapi.mcp.core.fixture.reading
import com.davils.kapi.mcp.core.fixture.text
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds

private const val DONE: String = "done"
private const val FIELD: String = "size"

class CatalogHandlerTest : FunSpec({
    test("contains what a handler throws and never passes its text on") {
        catalogOf(files { error("password=1") }).call(READ, arguments()) shouldBe
            CallOutcome.Failed("IllegalStateException")
        catalogOf(files { throw NotImplementedError() }).call(READ, arguments()) shouldBe
            CallOutcome.Failed("NotImplementedError")
    }

    test("a timeout of a handler never cancels the caller") {
        runTest {
            val catalog = catalogOf(files { withTimeout(1.milliseconds) { awaitCancellation() } })

            catalog.call(READ, arguments()) shouldBe CallOutcome.Failed("IllegalStateException")
        }
    }

    test("ends a handler that takes too long") {
        runTest {
            val catalog = catalogOf(files { awaitCancellation() }) { limits { callTimeout = 5.milliseconds } }

            catalog.call(READ, arguments()) shouldBe CallOutcome.TimedOut
        }
    }

    test("a result must match the schema of the tool unless it is an error") {
        val results = listOf(
            ToolResult.structured(arguments(FIELD to "1")),
            ToolResult.structured(arguments()),
            ToolResult.text(DONE),
            ToolResult.failure(DONE),
        )
        val outcomes = results.map { result ->
            val contribution = contribution(FILES) {
                reading(block = { output = objectSchema(FIELD) }) { result }
            }
            catalogOf(contribution).call(READ, arguments())
        }

        val mismatch = CallOutcome.Failed("OutputMismatch")
        outcomes shouldContainExactly
            listOf(CallOutcome.Answered(results.first()), mismatch, mismatch, CallOutcome.Answered(results.last()))
    }

    test("a check that fails refuses the arguments") {
        val catalog = catalog(schemas = { Outcome.Success(SchemaCheck { error("broken") }) })
        catalog.add(files())

        catalog.call(READ, arguments()) shouldBe
            invalid("" to "could not be checked")
    }

    test("passes progress on and never fails when nobody listens") {
        val reports = mutableListOf<String>()
        val catalog = catalogOf(
            files { call ->
                call.context.progress(1.0, total = 2.0, message = "half")
                ToolResult.text(DONE)
            },
        )
        val listening = callContext {
            onProgress(
                ProgressSink { done, total, message ->
                    reports += "$done of ${total ?: "none"}: ${message.orEmpty()}"
                },
            )
        }
        val failing = callContext { onProgress(ProgressSink { _, _, _ -> error("gone") }) }

        val contexts = listOf(listening, failing, CallContext.EMPTY)
        contexts.map { context -> catalog.call(READ, arguments(), context).text() } shouldContainExactly
            List(contexts.size) { DONE }
        contexts.map(CallContext::isProgressWanted) shouldContainExactly listOf(true, true, false)
        reports shouldContainExactly listOf("1.0 of 2.0: half")
    }

    test("tools that call each other stop at a depth") {
        val catalog = catalogOf { approvalPolicy = ApprovalPolicy.NEVER }
        val depths = mutableListOf<Int>()
        val contribution = files { call ->
            depths += call.context.depth
            catalog.call(READ, arguments(), call.context.nested())
            ToolResult.text(DONE)
        }
        catalog.add(contribution)

        catalog.call(READ, arguments()).text() shouldBe DONE
        depths shouldContainExactly (0..ContributionLimits.MAX_CALL_DEPTH).toList()
        val deep = callContext { depth = ContributionLimits.MAX_CALL_DEPTH + 1 }
        catalog.call(READ, arguments(), deep) shouldBe CallOutcome.Refused(Refusal.TooDeep)
    }
})
