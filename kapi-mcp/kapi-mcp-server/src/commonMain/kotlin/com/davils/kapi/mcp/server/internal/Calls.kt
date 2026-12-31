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

import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.reply.InputRequired
import com.davils.kapi.mcp.core.reply.PromptReply
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.core.reply.ToolReply
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.protocol.core.json.ReplyJson
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.ParamsReader
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal class Calls(
    private val catalog: Catalog,
    private val freshness: Freshness,
    private val rounds: Rounds,
    private val tasks: Tasks?,
) {
    suspend fun tool(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        ParamsReader.tool(inquiry.params).flatMap { params ->
            val work = ToolWork({ context -> catalog.call(params.name, params.arguments, context) }, ::answered)
            val holding = tasks?.takeIf { found -> found.isFor(inquiry) }
            holding?.run(inquiry, work)
                ?: rounds.run(inquiry, work.call).flatMap { ended -> turned(ended, work.written) }
        }

    suspend fun resource(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        ParamsReader.uri(inquiry.params).flatMap { uri ->
            val turn = rounds.run(inquiry) { context -> catalog.read(uri, context) }
            turn.flatMap { ended ->
                turned(ended) { outcome -> served(outcome, missing(uri)) { reply -> resultOf(reply, uri, inquiry) } }
            }
        }

    suspend fun prompt(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        ParamsReader.prompt(inquiry.params).flatMap { params ->
            val turn = rounds.run(inquiry) { context -> catalog.render(params.name, params.arguments, context) }
            turn.flatMap { ended -> turned(ended) { outcome -> served(outcome, UNKNOWN_PROMPT, ::resultOf) } }
        }

    suspend fun completion(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        ParamsReader.completion(inquiry.params).flatMap { query ->
            inquiry.context().flatMap { context ->
                served(catalog.complete(query, context), UNKNOWN_REFERENCE) { completion ->
                    Outcome.Success(ReplyJson.completion(completion))
                }
            }
        }

    private fun <R : Any> turned(
        turn: Turn<R>,
        write: (CallOutcome<R>) -> Outcome<JsonObject, ProtocolFailure>,
    ): Outcome<JsonObject, ProtocolFailure> = when (turn) {
        is Turn.Asking -> Outcome.Success(turn.questions)
        is Turn.Ended -> write(turn.outcome)
    }

    private fun answered(outcome: CallOutcome<ToolReply>): Outcome<JsonObject, ProtocolFailure> = when (outcome) {
        is CallOutcome.Answered -> Outcome.Success(ReplyJson.tool(resultOf(outcome.reply)))

        CallOutcome.Unknown -> Outcome.Failure(UNKNOWN_TOOL)

        is CallOutcome.Invalid, is CallOutcome.Refused, is CallOutcome.Unavailable, CallOutcome.TimedOut,
        is CallOutcome.Failed,
        -> Outcome.Success(ReplyJson.tool(ToolResult.failure(Unserved.textOf(outcome))))
    }

    private fun resultOf(reply: ToolReply): ToolResult = when (reply) {
        is ToolResult -> reply
        is InputRequired -> ToolResult.failure(Unserved.INPUT_NEEDED)
    }

    private fun resultOf(reply: ResourceReply, uri: String, inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        when (reply) {
            is ResourceResult -> Outcome.Success(freshness.stamped(ReplyJson.resource(reply), inquiry))
            is InputRequired -> Outcome.Failure(ASKING)
            ResourceMissing -> Outcome.Failure(missing(uri))
        }

    private fun resultOf(reply: PromptReply): Outcome<JsonObject, ProtocolFailure> = when (reply) {
        is PromptResult -> Outcome.Success(ReplyJson.prompt(reply))
        is InputRequired -> Outcome.Failure(ASKING)
    }

    private fun <R : Any> served(
        outcome: CallOutcome<R>,
        unknown: ProtocolFailure,
        write: (R) -> Outcome<JsonObject, ProtocolFailure>,
    ): Outcome<JsonObject, ProtocolFailure> {
        if (outcome is CallOutcome.Answered) return write(outcome.reply)
        return Outcome.Failure(Unserved.failureOf(outcome, unknown))
    }

    private fun missing(uri: String): ProtocolFailure = ProtocolFailure(
        code = ErrorCodes.INVALID_PARAMS,
        message = "There is no such resource",
        data = JsonObject(mapOf("uri" to JsonPrimitive(uri))),
    )

    private companion object {
        val UNKNOWN_TOOL: ProtocolFailure = ProtocolFailure.invalidParams("There is no such tool")

        val UNKNOWN_PROMPT: ProtocolFailure = ProtocolFailure.invalidParams("There is no such prompt")

        val UNKNOWN_REFERENCE: ProtocolFailure = ProtocolFailure.invalidParams("There is nothing of that name")

        val ASKING: ProtocolFailure = ProtocolFailure(ErrorCodes.INTERNAL, Unserved.INPUT_NEEDED)
    }
}
