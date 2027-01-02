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
import com.davils.kapi.mcp.core.approval.ApprovalPolicy
import com.davils.kapi.mcp.core.approval.ApprovalRequest
import com.davils.kapi.mcp.core.approval.ApprovalRequirement
import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.fixture.DELETE
import com.davils.kapi.mcp.core.fixture.FILES
import com.davils.kapi.mcp.core.fixture.READ
import com.davils.kapi.mcp.core.fixture.arguments
import com.davils.kapi.mcp.core.fixture.catalogOf
import com.davils.kapi.mcp.core.fixture.files
import com.davils.kapi.mcp.core.fixture.objectSchema
import com.davils.kapi.mcp.core.fixture.reading
import com.davils.kapi.mcp.core.fixture.reply
import com.davils.kapi.mcp.core.fixture.text
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val DONE: String = "done"
private const val PATH: String = "path"
private const val CONFIRMATION: String = "kapi.approval"
private const val NAME: String = "name"
private const val SHOWN: Int = 900

private val given = arguments(PATH to "a.txt")
private val accepted: Map<String, InputAnswer> = mapOf(CONFIRMATION to InputAnswer.Accepted(arguments()))
private val asking: ApprovalGate = ApprovalGate { ApprovalDecision.AskCaller }
private val expired: CallOutcome<Nothing> = CallOutcome.Refused(Refusal.ApprovalExpired)
private val overloaded: CallOutcome<Nothing> = CallOutcome.Unavailable(Unavailability.Overloaded)

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogApprovalTest : FunSpec({
    test("a tool that changes something is refused without an approver") {
        val catalog = catalogOf(files())

        catalog.call(DELETE, given) shouldBe CallOutcome.Refused(Refusal.NoApprover)
        catalog.call(READ, given).text() shouldBe DONE
    }

    test("hints of a contribution that is not trusted count for nothing") {
        val foreign = contribution(FILES) {
            hasTrustedHints = false
            reading { ToolResult.text(DONE) }
        }

        catalogOf(foreign).call(READ, given) shouldBe CallOutcome.Refused(Refusal.NoApprover)
    }

    test("asks the approver about exactly this call") {
        val asked = mutableListOf<ApprovalRequest>()
        val caller = Caller(principal("ada"))
        val catalog = catalogOf(files()) {
            limits { approvalTimeout = 7.seconds }
            approvalGate = ApprovalGate { request ->
                asked += request
                ApprovalDecision.Approved("grace")
            }
        }

        catalog.call(DELETE, given, callContext { this.caller = caller }).text() shouldBe DONE
        val request = asked.single()
        request.tool.name shouldBe DELETE
        listOf(request.arguments, request.caller, request.timeout) shouldContainExactly listOf(given, caller, 7.seconds)
        request.toString() shouldContain request.id
    }

    test("a call whose arguments a person would not see whole is refused") {
        val catalog = catalogOf(files()) { approvalGate = asking }
        val long = arguments(PATH to "a".repeat(SHOWN))

        catalog.call(DELETE, long) shouldBe
            CallOutcome.Refused(Refusal.NotApproved, "The arguments are too long to show them to a person")
        (catalog.call(DELETE, given) is CallOutcome.Answered) shouldBe true
    }

    test("a refusal, a failure and silence keep the tool from running") {
        runTest {
            val calls = mutableListOf<String>()
            val contribution = files {
                calls += READ
                ToolResult.text(DONE)
            }
            val gates = listOf(
                ApprovalGate { ApprovalDecision.Rejected("too risky") },
                ApprovalGate { error("dialog is gone") },
                ApprovalGate { awaitCancellation() },
            )
            val outcomes = gates.map { gate ->
                catalogOf(contribution) { approvalGate = gate }.call(DELETE, given)
            }

            outcomes shouldContainExactly listOf(
                CallOutcome.Refused(Refusal.NotApproved, "too risky"),
                CallOutcome.Failed("IllegalStateException"),
                expired,
            )
            calls.shouldBeEmpty()
        }
    }

    test("the policy decides and one that throws forbids") {
        fun catalogWith(policy: ApprovalPolicy) = catalogOf(files()) { approvalPolicy = policy }

        val direct = catalogWith(ApprovalPolicy.NEVER)
        direct.call(DELETE, given).text() shouldBe DONE
        catalogWith(ApprovalPolicy.ALWAYS).call(READ, given) shouldBe CallOutcome.Refused(Refusal.NoApprover)
        catalogWith { _, _ -> ApprovalRequirement.Forbidden }.call(READ, given) shouldBe
            CallOutcome.Refused(Refusal.Forbidden)
        catalogWith { _, _ -> error("broken") }.call(READ, given) shouldBe CallOutcome.Refused(Refusal.Forbidden)
    }

    test("the caller confirms and the tool runs once") {
        val catalog = catalogOf(files()) { approvalGate = asking }
        val question = catalog.call(DELETE, given).question()

        question.requests
            .single()
            .shouldBeInstanceOf<InputRequest.Form>()
            .message shouldContain "a.txt"
        catalog.call(DELETE, given, answering(question, accepted)).text() shouldBe DONE
        catalog.call(DELETE, given, answering(question, accepted)) shouldBe expired
    }

    test("a confirmation counts only for the same call of the same caller") {
        val catalog = catalogOf(files()) { approvalGate = asking }
        val others: List<suspend (InputRequired) -> CallOutcome<ToolReply>> = listOf(
            { question -> catalog.call(DELETE, arguments(PATH to "b.txt"), answering(question, accepted)) },
            { question -> catalog.call(DELETE, given, answering(question, accepted, Caller(principal("eve")))) },
            { question ->
                catalog.replace(files())
                catalog.call(DELETE, given, answering(question, accepted))
            },
        )

        others.map { other -> other(catalog.call(DELETE, given).question()) } shouldContainExactly
            List(others.size) { expired }
    }

    test("a confirmation an agent gets for one person counts for nobody else") {
        val catalog = catalogOf(files()) { approvalGate = asking }
        val [ada, bob] = listOf("ada", "bob").map { name ->
            Caller(principal("agent") { actingFor(principal(name)) })
        }
        val outcomes = listOf(bob, ada).map { caller ->
            val question = catalog.call(DELETE, given, callContext { this.caller = ada }).question()
            catalog.call(DELETE, given, answering(question, accepted, caller))
        }

        outcomes.first() shouldBe expired
        outcomes.last().text() shouldBe DONE
    }

    test("a caller that declines or says nothing gets nothing") {
        val catalog = catalogOf(files()) { approvalGate = asking }
        val answers = listOf(
            mapOf(CONFIRMATION to InputAnswer.Declined),
            mapOf(CONFIRMATION to InputAnswer.Cancelled),
            emptyMap(),
        )

        answers.map { given(catalog, it) } shouldContainExactly
            List(answers.size) { CallOutcome.Refused(Refusal.NotApproved) }
        val invented = callContext {
            state = JsonPrimitive("approved")
            this.answers = accepted
        }
        val question = catalog.call(DELETE, given, invented).question()
        question.requests.size shouldBe 1
    }

    test("a confirmation expires") {
        val time = TestTimeSource()
        val catalog = catalogOf(files()) {
            approvalGate = asking
            timeSource = time
            limits { approvalTimeout = 1.minutes }
        }
        val question = catalog.call(DELETE, given).question()
        time += 1.minutes

        catalog.call(DELETE, given, answering(question, accepted)) shouldBe expired
    }

    test("no more confirmations wait than allowed, and expired ones make room") {
        val time = TestTimeSource()
        val catalog = catalogOf(files()) {
            approvalGate = asking
            timeSource = time
            limits { maxPendingApprovals = 1 }
        }

        catalog.call(DELETE, given).question()
        catalog.call(DELETE, given) shouldBe overloaded
        time += 2.minutes
        catalog.call(DELETE, given).question()
    }

    test("no more approvers are asked at once than allowed") {
        runTest {
            val catalog = catalogOf(files()) {
                approvalGate = ApprovalGate { awaitCancellation() }
                limits { maxPendingApprovals = 1 }
            }
            val waiting = async { catalog.call(DELETE, given) }
            runCurrent()

            catalog.call(DELETE, given) shouldBe overloaded
            waiting.await() shouldBe expired
        }
    }

    test("a tool asks its own question without a second approval") {
        val approvals = mutableListOf<ApprovalRequest>()
        val catalog = catalogOf(files(::renaming)) {
            approvalGate = ApprovalGate { request ->
                approvals += request
                ApprovalDecision.Approved()
            }
        }
        val question = catalog.call(DELETE, given).question()
        val answers = mapOf(NAME to InputAnswer.Accepted(arguments(NAME to "b.txt")))

        question.requests.single().key shouldBe NAME
        catalog.call(DELETE, given, answering(question, answers)).text() shouldBe """"step" "b.txt""""
        approvals.size shouldBe 1
        catalog.call(DELETE, given, answering(question, answers)) shouldBe expired
    }

    test("a tool that runs without an approval keeps its state") {
        val catalog = catalogOf(files(::renaming))
        val question = catalog.call(READ, given).question()
        val answers = mapOf(NAME to InputAnswer.Accepted(arguments(NAME to "c.txt")))

        catalog.call(READ, given, answering(question, answers)).text() shouldBe """"step" "c.txt""""
    }

    test("a question after an approval needs a place to wait") {
        val catalog = catalogOf(files(::renaming)) {
            approvalGate = ApprovalGate { ApprovalDecision.Approved() }
            limits { maxPendingApprovals = 1 }
        }

        catalog.call(DELETE, given).question()
        catalog.call(DELETE, given) shouldBe overloaded
    }

    test("nobody takes the places of others that wait for an approval") {
        runTest {
            val approver = ApprovalGate { request ->
                ApprovalDecision.AskCaller.takeIf { request.caller.principal?.id == "ada" } ?: awaitCancellation()
            }
            val catalog = catalogOf(files()) {
                approvalGate = approver
                limits { maxPendingApprovalsPerPrincipal = 1 }
            }
            val [ada, bob, eve] = listOf("ada", "bob", "eve").map { name ->
                callContext { caller = Caller(principal(name)) }
            }
            val waiting = listOf(bob, eve).map { context -> async { catalog.call(DELETE, given, context) } }
            runCurrent()

            catalog.call(DELETE, given, ada).question()
            listOf(ada, bob).map { context -> catalog.call(DELETE, given, context) } shouldContainExactly
                List(size = 2) { overloaded }
            waiting.map { call -> call.await() } shouldContainExactly List(size = 2) { expired }
        }
    }
})

private fun renaming(call: ToolCall): ToolReply {
    val answer = call.context.answers[NAME] as? InputAnswer.Accepted
    val question = InputRequest.Form(key = NAME, message = "Which name?", schema = objectSchema(NAME))
    val state = call.context.state ?: JsonPrimitive("none")
    return answer?.let { found -> ToolResult.text("$state ${found.content.getValue(NAME)}") }
        ?: InputRequired(listOf(question), JsonPrimitive("step"))
}

private fun CallOutcome<ToolReply>.question(): InputRequired = reply().shouldBeInstanceOf<InputRequired>()

private fun answering(
    question: InputRequired,
    given: Map<String, InputAnswer>,
    by: Caller = Caller.ANONYMOUS,
): CallContext = callContext {
    caller = by
    state = question.state
    answers = given
}

private suspend fun given(catalog: Catalog, answers: Map<String, InputAnswer>): CallOutcome<ToolReply> =
    catalog.call(DELETE, given, answering(catalog.call(DELETE, given).question(), answers))
