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
import com.davils.kapi.mcp.core.approval.ApprovalPolicy
import com.davils.kapi.mcp.core.audit.CallAudit
import com.davils.kapi.mcp.core.call.ArgumentProblem
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.CallInterceptor
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.catalog.CatalogLimits
import com.davils.kapi.mcp.core.catalog.CatalogNaming
import com.davils.kapi.mcp.core.catalog.CatalogRefusal
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.core.catalog.SchemaCheck
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kapi.mcp.core.catalog.catalog
import com.davils.kapi.mcp.core.fixture.DELETE
import com.davils.kapi.mcp.core.fixture.FILES
import com.davils.kapi.mcp.core.fixture.READ
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.fixture.files
import com.davils.kapi.mcp.core.fixture.invalid
import com.davils.kapi.mcp.core.fixture.objectSchema
import com.davils.kapi.mcp.core.fixture.reading
import com.davils.kapi.mcp.core.fixture.requiringSchemas
import com.davils.kapi.mcp.core.fixture.text
import com.davils.kapi.mcp.core.internal.typeOf
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.toolHints
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration

private const val FILE: String = "file:///{path}"
private const val PLACE: String = "file:///a"
private const val DONE: String = "done"
private const val OUTSIDE: Int = 4

class BoundsTest : FunSpec({
    test("a tool that asks for an approval waits for one, whatever the policy allows") {
        val asked = mutableListOf<String>()
        val guarded = contribution(FILES) {
            reading(block = { isApprovalRequired = true }) { ToolResult.text(DONE) }
        }
        val open = catalogOf(guarded) { approvalPolicy = ApprovalPolicy.NEVER }
        val attended = catalogOf(guarded) {
            approvalGate = ApprovalGate { request -> ApprovalDecision.Approved().also { asked += request.tool.name } }
        }

        open.call(READ, arguments()) shouldBe CallOutcome.Refused(Refusal.NoApprover)
        attended.call(READ, arguments()).text() shouldBe DONE
        asked shouldContainExactly listOf(READ)
    }

    test("a template that finds nothing answers as an unknown resource") {
        val catalog = catalogOf(
            contribution(FILES) {
                resource(uri = PLACE, name = "a") { read { ResourceMissing } }
                template(uriTemplate = FILE, name = "file") { read { ResourceMissing } }
            },
        )

        catalog.read(PLACE) shouldBe CallOutcome.Unknown
        catalog.read("file:///b") shouldBe CallOutcome.Unknown
        catalog.read("http://b") shouldBe CallOutcome.Unknown
        "$ResourceMissing" shouldBe "ResourceMissing"
    }

    test("completes nothing for a prompt nobody declared") {
        val query = CompletionQuery(target = CompletionTarget.Prompt("files_none"), argument = "a", value = "")

        catalogOf(files()).complete(query) shouldBe CallOutcome.Unknown
    }

    test("a compiler that throws refuses the tool and a check that throws the call") {
        val broken = catalog(SchemaCompiler { error(DONE) })
        val unchecked = catalog(SchemaCompiler { Outcome.Success(SchemaCheck { error(DONE) }) })
        val refusal = broken.add(files())
        val _ = unchecked.add(files())

        ((refusal as? Outcome.Failure)?.failure as? CatalogRefusal.SchemaRefused)?.tool shouldBe "read"
        unchecked.call(READ, arguments()) shouldBe invalid("" to "could not be checked")
    }

    test("a compiler that refuses the schema of a result refuses the tool") {
        val picky = catalog(
            SchemaCompiler { schema ->
                val isRefused = "required" in schema
                Outcome.Failure("no").takeIf { isRefused } ?: Outcome.Success(SchemaCheck { emptyList() })
            },
        )
        val answering = contribution(FILES) {
            reading(block = { output = objectSchema("a") }) { ToolResult.text(DONE) }
        }

        picky.add(answering) shouldBe Outcome.Failure(CatalogRefusal.SchemaRefused(tool = "read", reason = "no"))
    }

    test("a tool without a schema for its result answers what it likes") {
        val catalog = catalogOf(files { ToolResult.structured(objectSchema()) }) {
            approvalPolicy = ApprovalPolicy.NEVER
            intercept(CallInterceptor { call, next -> next(call) })
        }

        catalog.call(DELETE, arguments()) shouldBe CallOutcome.Answered(ToolResult.structured(objectSchema()))
    }

    test("a schema has the text object as its type") {
        val types: List<JsonElement> =
            listOf(JsonPrimitive(1), JsonPrimitive("array"), JsonArray(listOf(JsonPrimitive("object"))))
        val refusals = types.map { type ->
            shouldThrow<ValidationException> {
                contribution(FILES) {
                    reading(block = { input = JsonObject(mapOf("type" to type)) }) { ToolResult.text(DONE) }
                }
            }
        }

        refusals.flatMap(::codesOf) shouldContainExactly List(types.size) { ContributionViolationCodes.INVALID_SCHEMA }
    }

    test("limits lie between their bounds") {
        val refusal = shouldThrow<ValidationException> {
            catalog(requiringSchemas) {
                limits {
                    maxTools = 0
                    maxPrompts = Int.MAX_VALUE
                    callTimeout = Duration.ZERO
                    approvalTimeout = CatalogLimits.MAX_TIMEOUT * 2
                }
            }
        }

        codesOf(refusal) shouldContainExactly List(OUTSIDE) { ViolationCode.OUT_OF_RANGE }
    }

    test("a contribution holds a bounded number of entries") {
        val refusal = shouldThrow<ValidationException> {
            contribution(FILES) {
                repeat(ContributionLimits.MAX_ENTRIES + 1) { index ->
                    resource(uri = "file:///$index", name = "a") { read { ResourceMissing } }
                }
            }
        }

        codesOf(refusal) shouldContainExactly listOf(ViolationCode.TOO_MANY)
    }

    test("a separator is a short mark") {
        listOf("", "a", "Z", "0", "-----", "/", ":", "[", "`", "~").forEach { separator ->
            shouldThrow<IllegalArgumentException> { CatalogNaming.prefixed(separator) }
        }
        CatalogNaming.prefixed("--").nameOf(namespace = "a", name = "b") shouldBe "a--b"
    }

    test("an anonymous failure has a name too") {
        typeOf(object : IllegalStateException(DONE) {}) shouldBe "Throwable"
        typeOf(IllegalStateException(DONE)) shouldBe "IllegalStateException"
    }

    test("hints of one tool serve another") {
        val shared = toolHints { isReadOnly = true }
        val catalog = catalogOf(
            contribution(FILES) {
                tool("read") {
                    hints(shared)
                    handle { ToolResult.text(DONE) }
                }
            },
        )

        val offered = catalog.snapshot.tools.single()
        offered.definition.hints shouldBe shared
        catalog.call(READ, arguments()).text() shouldBe DONE
    }

    test("settings show what is not set") {
        "${catalog(requiringSchemas).settings}" shouldBe "CatalogSettings(CatalogNaming(separator=_), " +
            "hasApprovalGate=false, interceptorReach=Own, isAudited=false, ${catalog(requiringSchemas).settings.limits})"
        "${catalog(requiringSchemas) { audit = CallAudit { } }.settings}" shouldContain "isAudited=true"
    }

    test("a decision without a name or a reason compares too") {
        ApprovalDecision.Approved().hashCode() shouldBe ApprovalDecision.Approved().hashCode()
        ApprovalDecision.Rejected().hashCode() shouldBe ApprovalDecision.Rejected().hashCode()
    }

    test("progress without a listener goes nowhere") {
        CallContext.EMPTY.progress(1.0)
        toolHints { isReadOnly = true }.isDestructive shouldBe false
        ArgumentProblem(pointer = "", message = DONE).message shouldBe DONE
    }
})

private fun codesOf(refusal: ValidationException): List<ViolationCode> =
    refusal.report.violations.map { violation -> violation.code }
