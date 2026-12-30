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

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.call.Unavailability
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kore.core.failure.attempted

internal class InterceptorChain(
    private val links: List<BoundInterceptor>,
    private val last: suspend (ToolCall) -> CallOutcome<ToolReply>,
) {
    suspend fun run(call: ToolCall): CallOutcome<ToolReply> = step(0, call)

    private suspend fun step(index: Int, call: ToolCall): CallOutcome<ToolReply> {
        val link = links.getOrNull(index) ?: return last(call)
        return link.gate?.let { gate -> held(gate) { passed(link, index, call) } } ?: passed(link, index, call)
    }

    private suspend fun held(gate: CallGate, block: suspend () -> CallOutcome<ToolReply>): CallOutcome<ToolReply> {
        if (!gate.tryEnter()) return CallOutcome.Unavailable(Unavailability.Draining)
        try {
            return gate.unlessWithdrawn(block)
        } finally {
            gate.leave()
        }
    }

    private suspend fun passed(link: BoundInterceptor, index: Int, call: ToolCall): CallOutcome<ToolReply> {
        val outcome = attempted {
            link.interceptor.intercept(call) { changed -> step(index + 1, call.withArguments(changed.arguments)) }
        }
        return outcome.getOrElse { failure -> CallOutcome.Failed(typeOf(failure)) }
    }
}
