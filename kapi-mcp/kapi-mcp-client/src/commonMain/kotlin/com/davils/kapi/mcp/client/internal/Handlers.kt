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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.RemoteFailureException
import com.davils.kapi.mcp.client.ServerDetails
import com.davils.kapi.mcp.client.internal.listening.Offers
import com.davils.kapi.mcp.core.catalog.CompletionQuery
import com.davils.kapi.mcp.core.catalog.CompletionTarget
import com.davils.kapi.mcp.core.completion.Completer
import com.davils.kapi.mcp.core.prompt.PromptRequest
import com.davils.kapi.mcp.core.reply.PromptReply
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.core.resource.ResourceRequest
import com.davils.kapi.mcp.core.tool.ToolCall
import com.davils.kore.core.outcome.getOrElse
import kotlinx.coroutines.flow.Flow

internal class Handlers(
    private val server: String,
    private val remote: Remote,
    private val passage: Passage,
    private val updates: ((String) -> Flow<Unit>)?,
) {
    suspend fun call(name: String, call: ToolCall): ToolReply {
        val outcome = remote.call(name = name, arguments = call.arguments, context = passage.nested(call.context))
        return outcome.getOrElse { failure -> ToolResult.failure(FailureTexts.of(server, failure)) }
    }

    suspend fun read(request: ResourceRequest): ResourceReply {
        val outcome = remote.read(request.uri, passage.nested(request.context))
        return outcome.getOrElse(::thrown)
    }

    suspend fun render(name: String, request: PromptRequest): PromptReply {
        val outcome = remote.render(
            name = name,
            arguments = request.arguments,
            context = passage.nested(request.context),
        )
        return outcome.getOrElse(::thrown)
    }

    fun updatesOf(uri: String, details: ServerDetails): Flow<Unit>? {
        val areTold = Offers(details.capabilities).areResourcesTold
        return updates?.takeIf { areTold }?.invoke(uri)
    }

    fun templateCompleter(uriTemplate: String, details: ServerDetails): Completer? =
        completer(CompletionTarget.Template(uriTemplate), details)

    fun promptCompleter(name: String, details: ServerDetails): Completer? =
        completer(CompletionTarget.Prompt(name), details)

    private fun completer(target: CompletionTarget, details: ServerDetails): Completer? {
        if ("completions" !in details.capabilities) return null
        return Completer { request ->
            val query = CompletionQuery(
                target = target,
                argument = request.argument,
                value = request.value,
                resolved = request.resolved,
            )
            remote.complete(query, passage.nested(request.context)).getOrElse(::thrown)
        }
    }

    private fun thrown(failure: RemoteFailure): Nothing = throw RemoteFailureException(failure)
}
