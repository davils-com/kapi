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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.call.ArgumentProblem
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Refusal
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.server.fixture.HIDDEN_DETAIL
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain

private val unknown: ProtocolFailure = ProtocolFailure.invalidParams("nothing here")

private val invalid: CallOutcome<Nothing> = CallOutcome.Invalid(
    listOf(
        ArgumentProblem(pointer = "", message = "is no object"),
        ArgumentProblem(pointer = "/a", message = "is required"),
    ),
)

class UnservedTest : FunSpec({
    test("every refusal and every cause has a text of its own") {
        val refusals = Refusal.entries.map { refusal -> CallOutcome.Refused(refusal) }
        val causes = Unavailability.entries.map { cause -> CallOutcome.Unavailable(cause) }
        val outcomes = refusals +
            causes +
            CallOutcome.TimedOut +
            CallOutcome.Unknown +
            CallOutcome.Failed(
                HIDDEN_DETAIL,
            )
        outcomes.map(Unserved::textOf).toSet().size shouldBe outcomes.size
    }

    test("what was answered has nothing to say here") {
        Unserved.textOf(CallOutcome.Answered(HIDDEN_DETAIL)) shouldBe Unserved.textOf(CallOutcome.Failed(HIDDEN_DETAIL))
    }

    test("a refusal says why, a failure never does") {
        Unserved.textOf(CallOutcome.Refused(Refusal.NotApproved, "Not today.")) shouldEndWith " Not today."
        Unserved.textOf(CallOutcome.Failed(HIDDEN_DETAIL)) shouldNotContain HIDDEN_DETAIL
        Unserved.failureOf(CallOutcome.Failed(HIDDEN_DETAIL), unknown).toString() shouldNotContain HIDDEN_DETAIL
    }

    test("problems of the arguments come one per line") {
        Unserved.textOf(invalid) shouldBe "The arguments are not valid:\n- / is no object\n- /a is required"
    }

    test("what a client did wrong has another code than what the server cannot do") {
        Unserved.failureOf(CallOutcome.Unknown, unknown) shouldBe unknown
        Unserved.failureOf(invalid, unknown).code shouldBe ErrorCodes.INVALID_PARAMS
        val broken = listOf(
            CallOutcome.Refused(Refusal.Forbidden),
            CallOutcome.Unavailable(Unavailability.Draining),
            CallOutcome.TimedOut,
            CallOutcome.Failed(HIDDEN_DETAIL),
        )
        (broken + CallOutcome.Answered("late")).forEach { outcome ->
            Unserved.failureOf(outcome, unknown).code shouldBe
                ErrorCodes.INTERNAL
        }
    }
})
