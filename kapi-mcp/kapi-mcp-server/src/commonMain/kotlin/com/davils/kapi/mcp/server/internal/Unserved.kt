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
import com.davils.kore.core.annotation.DavilsInternal

internal object Unserved {
    const val INPUT_NEEDED: String = "It needs input of the user, which this client cannot be asked for."

    fun failureOf(outcome: CallOutcome<*>, unknown: ProtocolFailure): ProtocolFailure = when (outcome) {
        CallOutcome.Unknown -> unknown

        is CallOutcome.Invalid -> ProtocolFailure.invalidParams(textOf(outcome))

        is CallOutcome.Refused, is CallOutcome.Unavailable, CallOutcome.TimedOut, is CallOutcome.Failed,
        is CallOutcome.Answered,
        -> ProtocolFailure(ErrorCodes.INTERNAL, textOf(outcome))
    }

    fun textOf(outcome: CallOutcome<*>): String = when (outcome) {
        CallOutcome.Unknown -> {
            "There is nothing of that name."
        }

        is CallOutcome.Invalid -> {
            outcome.problems.joinToString(
                separator = "\n",
                prefix = "The arguments are not valid:\n",
                transform = ::lineOf,
            )
        }

        is CallOutcome.Refused -> {
            listOfNotNull(textOf(outcome.refusal), outcome.reason).joinToString(" ")
        }

        is CallOutcome.Unavailable -> {
            textOf(outcome.cause)
        }

        CallOutcome.TimedOut -> {
            "It took too long and was ended. It may have run in part."
        }

        is CallOutcome.Failed, is CallOutcome.Answered -> {
            "It failed. It may have run in part."
        }
    }

    private fun lineOf(problem: ArgumentProblem): String = "- ${problem.pointer.ifEmpty { "/" }} ${problem.message}"

    private fun textOf(refusal: Refusal): String = when (refusal) {
        Refusal.Forbidden -> "It is not allowed."
        Refusal.NoApprover -> "It needs an approval, and nobody is there to give it."
        Refusal.NotApproved -> "It was not approved."
        Refusal.ApprovalExpired -> "Its approval expired."
        Refusal.Intercepted -> "It was stopped."
        Refusal.TooDeep -> "It is nested too deeply."
    }

    private fun textOf(cause: Unavailability): String = when (cause) {
        Unavailability.Draining -> "It takes no calls at the moment. Try again later."
        Unavailability.Withdrawn -> "It was withdrawn while it ran. It may have run in part."
        Unavailability.Overloaded -> "Too much runs at the moment. Try again later."
        Unavailability.Unaudited -> "It could not be recorded, so it did not run."
    }
}
