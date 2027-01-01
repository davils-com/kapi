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

import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.Places
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.core.catalog.CatalogLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.principal.withPrincipal
import kotlinx.coroutines.withTimeoutOrNull

internal class Execution(private val limits: CatalogLimits) {
    private val places: Places =
        Places(total = limits.maxConcurrentCalls, perPrincipal = limits.maxConcurrentCallsPerPrincipal)

    suspend fun <R : Any> run(gate: CallGate, caller: Caller, block: suspend () -> R): CallOutcome<R> {
        if (!places.take(caller.principal)) return CallOutcome.Unavailable(Unavailability.Overloaded)
        try {
            return entered(gate, caller, block)
        } finally {
            places.leave(caller.principal)
        }
    }

    private suspend fun <R : Any> entered(gate: CallGate, caller: Caller, block: suspend () -> R): CallOutcome<R> {
        if (!gate.tryEnter()) return CallOutcome.Unavailable(Unavailability.Draining)
        try {
            return gate.unlessWithdrawn { contained(caller, block) }
        } finally {
            gate.leave()
        }
    }

    private suspend fun <R : Any> contained(caller: Caller, block: suspend () -> R): CallOutcome<R> {
        val result = attempted { withTimeoutOrNull(limits.callTimeout) { invoked(caller, block) } }
        return result.fold(
            onSuccess = { reply -> reply?.let { found -> CallOutcome.Answered(found) } ?: CallOutcome.TimedOut },
            onFailure = { failure -> CallOutcome.Failed(typeOf(failure)) },
        )
    }

    private suspend fun <R : Any> invoked(caller: Caller, block: suspend () -> R): R {
        val principal = caller.principal ?: return block()
        return withPrincipal(principal, replacing = true) { block() }
    }
}
