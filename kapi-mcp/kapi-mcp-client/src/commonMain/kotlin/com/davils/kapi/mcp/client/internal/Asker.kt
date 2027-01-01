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

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kontinuity.core.backoff.exponential
import com.davils.kontinuity.core.backoff.jittered
import com.davils.kontinuity.core.backoff.proportional
import com.davils.kontinuity.retry.Retry
import com.davils.kontinuity.retry.retry
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.mapFailure
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(DavilsInternal::class)
internal class Asker(settings: ConnectionSettings, private val host: Host, private val gate: Gate) {
    private val logLevel: LogLevel? = settings.logLevel

    private val repeats: Retry = retry("kapi-mcp-connection") {
        maxAttempts = settings.limits.maxRepeats + 1
        backoff = exponential(initial = 200.milliseconds, maximum = 10.seconds).jittered(proportional())
        isFailingAfterMaxAttempts = false
        failures { ignore<Throwable>() }
        results { failIf<Outcome<*, *>>(::isPassing) }
    }

    suspend fun ask(question: Question): Outcome<JsonObject, RemoteFailure> {
        val answer = host.untilClosed {
            when (question.isRepeatable) {
                true -> repeats.execute { answered(question) }
                false -> answered(question)
            }
        }
        val known = answer ?: Outcome.Failure(Setback(RemoteFailure.Closed))
        return known.mapFailure { setback -> RemoteFailure.Closed.takeIf { host.isClosed } ?: setback.failure }
    }

    private suspend fun answered(question: Question): Outcome<JsonObject, Setback> {
        val first = heard(question)
        return first.takeUnless(::isSessionLost) ?: heard(question)
    }

    private suspend fun heard(question: Question): Outcome<JsonObject, Setback> = when (val open = host.opened()) {
        is Outcome.Success -> over(open.value.talk) { open.value.talk.ask(leveled(question, open.value)) }
        is Outcome.Failure -> open
    }

    private fun leveled(question: Question, open: Opened): Question {
        val level = logLevel.takeIf { open.details.protocolVersion == ProtocolVersions.STATELESS }
        return level?.let { found -> question.copy(params = Params.logging(question.params, found)) } ?: question
    }

    suspend fun <T : Any> over(talk: Talk, question: suspend () -> Outcome<T, Setback>): Outcome<T, Setback> {
        val outcome = gate.passing(question)
        if (isSessionLost(outcome)) {
            host.lose(talk)
            talk.close()
        }
        return outcome
    }

    private fun isSessionLost(outcome: Outcome<*, Setback>): Boolean =
        outcome is Outcome.Failure && outcome.failure.isSessionLost

    private fun isPassing(outcome: Outcome<*, *>): Boolean {
        val setback = (outcome as? Outcome.Failure)?.failure as? Setback
        return setback?.isPassing == true
    }
}
