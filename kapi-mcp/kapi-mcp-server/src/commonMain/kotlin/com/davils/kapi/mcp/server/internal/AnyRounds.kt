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

import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.server.QuestionSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome

@OptIn(DavilsInternal::class)
internal class AnyRounds(settings: QuestionSettings) : Rounds {
    private val sealed: Rounds = SealedRounds(settings)

    private val open: Rounds = OpenRounds(settings)

    override suspend fun <R : Any> run(
        inquiry: Inquiry,
        call: suspend (CallContext) -> CallOutcome<R>,
    ): Outcome<Turn<R>, ProtocolFailure> {
        val rounds = sealed.takeIf { inquiry.isStateless } ?: open
        return rounds.run(inquiry, call)
    }
}
