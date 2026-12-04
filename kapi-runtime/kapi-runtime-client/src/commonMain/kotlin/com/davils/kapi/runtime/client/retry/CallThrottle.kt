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

package com.davils.kapi.runtime.client.retry

import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.internal.CallCriticality
import com.davils.kapi.runtime.client.internal.RefusedAnswer
import com.davils.kontinuity.adaptive.AdaptiveThrottle
import com.davils.kontinuity.core.InstanceName
import com.davils.kontinuity.core.ResilienceKind
import com.davils.kontinuity.core.Stage
import com.davils.kore.core.concurrency.Criticality
import com.davils.kore.core.failure.isolated
import kotlinx.coroutines.currentCoroutineContext

/**
 * A stage of kontinuity that throttles the calls of a client adaptively, after Google's book on site reliability
 * engineering, and learns from the status of every answer; built by [CallProtection.throttle].
 *
 * Added to the protection of a client, such as `protection = resilience("payments") { stage(throttle) }`, it sees
 * every attempt of every call as an [Attempt]. An answer that the predicate of [CallProtection.throttle] marks, such
 * as `429` or `503`, counts as a request the server refused; every other answer, and an attempt that could not reach
 * the server or timed out, counts as accepted, and a failure counts as refused only when another stage of kontinuity
 * rejected the call. The throttle then rejects calls locally with the probability of [AdaptiveThrottle], ending them
 * as [com.davils.kapi.runtime.client.call.CallFailure.Rejected] without sending them. A call is throttled with its
 * [com.davils.kapi.runtime.client.call.Call.criticality], or as [Criticality.Critical] when it has none, so a call of
 * [Criticality.CriticalPlus] is never rejected locally. The predicate is code of the application: it runs contained,
 * and one that fails counts the answer as accepted.
 *
 * A throttle is safe to share between clients and coroutines; share one per server, so that every call to it counts.
 *
 * @property throttle the adaptive throttle of kontinuity, with its probability, snapshot and events.
 * @since 1.3.0
 */
public class CallThrottle internal constructor(
    public val throttle: AdaptiveThrottle,
    private val isRejection: (Exchange.Answered) -> Boolean,
) : Stage {
    override val name: InstanceName get() = throttle.name

    override val kind: ResilienceKind get() = throttle.kind

    override suspend fun <T> execute(block: suspend () -> T): T {
        val context = currentCoroutineContext()
        val criticality = context[CallCriticality]?.criticality ?: Criticality.Critical
        val refusals = mutableListOf<Pair<RefusedAnswer, T>>()
        try {
            return throttle.execute(criticality) { refused(block(), refusals) }
        } catch (refusal: RefusedAnswer) {
            val held = refusals.firstOrNull { (marker, _) -> marker === refusal } ?: throw refusal
            return held.second
        }
    }

    override fun toString(): String = "CallThrottle($throttle)"

    private fun <T> refused(result: T, refusals: MutableList<Pair<RefusedAnswer, T>>): T {
        val answered = (result as? Attempt)?.exchange as? Exchange.Answered
        val isRefused = answered != null && isolated { isRejection(answered) }.getOrDefault(false)
        if (!isRefused) return result
        val marker = RefusedAnswer()
        refusals += marker to result
        throw marker
    }
}
