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

import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.failureOrNull

internal class Gate(private val login: Login?) {
    suspend fun <T : Any> passing(question: suspend () -> Outcome<T, Setback>): Outcome<T, Setback> {
        val known = login ?: return question()
        return passed(known, question)
    }

    private suspend fun <T : Any> passed(
        login: Login,
        question: suspend () -> Outcome<T, Setback>,
    ): Outcome<T, Setback> {
        var seen = login.turns
        var outcome = question()
        var challenge = challengeOf(outcome)
        var left = login.maxAttempts
        while (challenge != null && left > 0 && login.isMet(challenge, seen)) {
            left -= 1
            seen = login.turns
            outcome = question()
            challenge = challengeOf(outcome)
        }
        return outcome
    }

    private fun challengeOf(outcome: Outcome<*, Setback>): Challenge? = outcome.failureOrNull()?.challenge
}
