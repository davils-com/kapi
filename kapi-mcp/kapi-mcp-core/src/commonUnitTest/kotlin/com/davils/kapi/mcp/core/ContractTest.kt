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

package com.davils.kapi.mcp.core

import com.davils.kapi.mcp.core.approval.ApprovalDecision
import com.davils.kapi.mcp.core.approval.ApprovalGate
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.CallInterceptor
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.catalog.CatalogLimits
import com.davils.kapi.mcp.core.catalog.CatalogNaming
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.completion.Completer
import com.davils.kapi.mcp.core.completion.Completion
import com.davils.kapi.mcp.core.fixture.DELETE
import com.davils.kapi.mcp.core.fixture.FILES
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.fixture.files
import com.davils.kapi.mcp.core.fixture.invalid
import com.davils.kapi.mcp.core.fixture.requiringSchemas
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kollect.core.trace.Tracer
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.milliseconds

private const val SECRET: String = "s3cret"
private const val FILE: String = "file:///{path}"
private const val PLACE: String = "file:///a"
private const val REVIEW: String = "review"
private const val CODE: String = "code"
private const val DONE: String = "done"

class ContractTest : FunSpec({
    test("definitions of prompts, resources and templates compare by what a client sees") {
        val [first, second] = List(2) { described("a") }
        val other = described("b")
        val definitions = listOf(first, second, other).map { contribution ->
            listOf(
                contribution.resources.single().definition,
                contribution.templates.single().definition,
                contribution.prompts.single().definition,
                contribution.servers.single(),
            )
        }

        definitions.first() shouldBe definitions[1]
        definitions.first().hashCode() shouldBe definitions[1].hashCode()
        val pairs = definitions.first().zip(definitions.last())
        pairs.forEach { [mine, foreign] -> mine shouldNotBe foreign }
        "${first.servers.single()}" shouldNotContain SECRET
    }

    test("requests show who asks but never what for") {
        val shown = mutableListOf<String>()
        val contribution = contribution(FILES) {
            tool("read") {
                hints { isReadOnly = true }
                handle { call -> ToolResult.text(DONE).also { shown += call.toString() } }
            }
            resource(uri = PLACE, name = "a") {
                read { request -> ResourceResult(emptyList()).also { shown += request.toString() } }
            }
            prompt(REVIEW) {
                argument(CODE)
                render { request -> PromptResult(emptyList()).also { shown += request.toString() } }
                complete(Completer { request -> Completion.NONE.also { shown += request.toString() } })
            }
        }
        val catalog = catalogOf(contribution) { naming = CatalogNaming.PLAIN }
        val secret = arguments(CODE to SECRET)

        catalog.call("read", secret)
        catalog.read(PLACE)
        catalog.render(REVIEW, mapOf(CODE to SECRET))
        catalog.complete(CompletionQuery(target = CompletionTarget.Prompt(REVIEW), argument = CODE, value = SECRET))

        shown shouldContainExactly listOf(
            "ToolCall(read, ${Caller.ANONYMOUS})",
            """ResourceRequest("$PLACE", ${Caller.ANONYMOUS})""",
            "PromptRequest(review, ${Caller.ANONYMOUS})",
            "CompletionRequest(code, ${Caller.ANONYMOUS})",
        )
    }

    test("the context of a call bounds what came with it") {
        val large = JsonArray(List(ContributionLimits.MAX_NODES) { JsonPrimitive(0) })
        val tooMany = List(ContributionLimits.MAX_QUESTIONS + 1) { index -> "$index" to InputAnswer.Declined }
        val refusal = shouldThrow<ValidationException> {
            callContext {
                metadata = JsonObject(mapOf("a" to large))
                state = large
                answers = tooMany.toMap()
                depth = -1
            }
        }

        refusal.report.violations.map { violation -> violation.code } shouldContainExactly
            listOf(ViolationCode.TOO_LONG, ViolationCode.TOO_LONG, ViolationCode.TOO_MANY, ViolationCode.OUT_OF_RANGE)
        "${CallContext.EMPTY}" shouldBe "CallContext(${Caller.ANONYMOUS}, depth=0)"
    }

    test("arguments past the limits are refused before anything reads them") {
        val deep = (0..ContributionLimits.MAX_DEPTH).fold<Int, JsonElement>(JsonPrimitive(1)) { inner, _ ->
            JsonArray(listOf(inner))
        }
        val catalog = catalogOf(files())

        catalog.call(DELETE, JsonObject(mapOf("a" to deep))) shouldBe
            invalid("" to "holds too many values or nests them too deeply")
    }

    test("settings show what is set and carry every limit") {
        val catalog = catalog(requiringSchemas) {
            intercept(CallInterceptor { call, next -> next(call) })
            approvalGate = ApprovalGate { ApprovalDecision.Rejected() }
            tracer = Tracer.None
            limits {
                maxResources = 1
                maxTemplates = 2
                maxPrompts = 3
                callTimeout = CatalogLimits.MAX_TIMEOUT
                approvalTimeout = 1.milliseconds
            }
        }
        val limits = catalog.settings.limits

        listOf(limits.maxResources, limits.maxTemplates, limits.maxPrompts) shouldContainExactly
            List(limits.maxPrompts) { index -> index + 1 }
        catalog.settings.toString() shouldBe "CatalogSettings(CatalogNaming(separator=_), hasApprovalGate=true, " +
            "interceptorReach=Own, isAudited=false, $limits)"
        limits.toString() shouldBe
            "CatalogLimits(maxTools=1024, maxConcurrentCalls=64, maxConcurrentCallsPerPrincipal=16, " +
            "callTimeout=1d, approvalTimeout=1ms)"
    }
})

private fun described(text: String): Contribution = contribution(FILES) {
    resource(uri = PLACE, name = "a") {
        description = text
        read { ResourceResult(emptyList()) }
    }
    template(uriTemplate = FILE, name = "file") {
        description = text
        read { ResourceResult(emptyList()) }
    }
    prompt(REVIEW) {
        argument(CODE) { description = text }
        render { PromptResult(emptyList()) }
    }
    server("tracker") {
        description = text
        endpoint = RemoteEndpoint.Process(executable = "/usr/bin/tracker", variables = mapOf("KEY" to SECRET))
    }
}
