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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.retry.Attempt
import com.davils.kore.core.failure.isolated
import kotlinx.coroutines.CompletableDeferred
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

private val abandoned: Exchange = Exchange.Failed(CallFailure.TimedOut)

internal class AttemptLedger(private val call: Call, private val unserved: ((Exchange.Answered) -> Boolean)?) {
    private val attempts: AtomicInt = AtomicInt(0)

    private val latest: AtomicReference<Exchange> = AtomicReference(abandoned)

    private val turn: AtomicReference<CompletableDeferred<Attempt>?> = AtomicReference(null)

    val last: Exchange get() = latest.load()

    suspend fun attempt(send: suspend (Int) -> Exchange): Attempt {
        if (call.isRetryable) return recorded(send(attempts.incrementAndFetch()))
        return gated(send)
    }

    private suspend fun gated(send: suspend (Int) -> Exchange): Attempt {
        val own = CompletableDeferred<Attempt>()
        val held = turn.compareAndExchange(expectedValue = null, newValue = own) ?: return passed(own, send)
        return held.await()
    }

    private suspend fun passed(own: CompletableDeferred<Attempt>, send: suspend (Int) -> Exchange): Attempt {
        try {
            val attempt = recorded(send(attempts.incrementAndFetch()))
            own.complete(attempt)
            if (attempt.isUnserved) turn.store(null)
            return attempt
        } finally {
            own.complete(Attempt(call, abandoned))
        }
    }

    private fun recorded(exchange: Exchange): Attempt {
        latest.store(exchange)
        return Attempt(call = call, exchange = exchange, isUnserved = isUnserved(exchange))
    }

    private fun isUnserved(exchange: Exchange): Boolean {
        val answered = exchange as? Exchange.Answered ?: return false
        val isAccepted = unserved?.let { predicate -> isolated { predicate(answered) }.getOrDefault(false) }
        return isAccepted == true
    }
}
