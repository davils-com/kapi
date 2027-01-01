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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.reply.InputAnswer
import com.davils.kapi.mcp.core.reply.InputKind
import com.davils.kapi.mcp.core.reply.InputRequired
import kotlinx.serialization.json.JsonElement

internal data class Round(
    val number: Int,
    val kinds: Map<String, InputKind>,
    val state: JsonElement?,
    val answers: Map<String, InputAnswer> = emptyMap(),
) {
    companion object {
        val FIRST: Round = Round(number = 0, kinds = emptyMap(), state = null)

        fun after(round: Round, question: InputRequired, answers: Map<String, InputAnswer> = emptyMap()): Round = Round(
            number = round.number + 1,
            kinds = question.requests.associate { request -> request.key to request.kind },
            state = question.state,
            answers = answers,
        )
    }
}
