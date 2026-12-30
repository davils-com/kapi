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

import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputRequired
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val APPROVAL: String = "approval"

private const val STATE: String = "state"

internal class Resumption private constructor(
    val approvalId: String?,
    val confirmation: InputAnswer?,
    val context: CallContext,
) {
    companion object {
        const val CONFIRMATION_KEY: String = "kapi.approval"

        fun of(context: CallContext): Resumption {
            val envelope = context.state as? JsonObject
            val id = envelope?.get(APPROVAL) as? JsonPrimitive
            return Resumption(
                approvalId = id?.contentOrNull,
                confirmation = context.answers[CONFIRMATION_KEY],
                context = context.resumed(answers = context.answers - CONFIRMATION_KEY, state = envelope?.get(STATE)),
            )
        }

        fun wrapped(reply: InputRequired, approvalId: String?): InputRequired {
            val members = mutableMapOf<String, JsonElement>()
            approvalId?.let { id -> members[APPROVAL] = JsonPrimitive(id) }
            reply.state?.let { state -> members[STATE] = state }
            return InputRequired(reply.requests, JsonObject(members))
        }
    }
}
