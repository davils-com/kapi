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

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.ClientSettings
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.retry.Attempt
import com.davils.kontinuity.core.rejectionOrNull
import com.davils.kontinuity.policy.Policy
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class Shield(private val settings: ClientSettings, private val telemetry: ClientTelemetry) {
    suspend fun shielded(call: Call, send: suspend () -> Exchange): Exchange {
        val protection = settings.protection ?: return send()
        var refused: Exchange? = null
        return try {
            coroutineScope {
                val scope = this
                guarded(protection, call) {
                    val exchange = send()
                    refused = exchange.takeIf(LocalRefusal::isLocal)
                    if (refused != null) scope.cancel()
                    scope.ensureActive()
                    exchange
                }
            }
        } catch (failure: IllegalStateException) {
            if (failure is CancellationException) currentCoroutineContext().ensureActive()
            refused ?: throw failure
        }
    }

    suspend fun opened(call: Call, sink: StreamSink, send: suspend (StreamSink) -> Exchange): Exchange =
        coroutineScope {
            val head = CompletableDeferred<Exchange>()
            val stream = async(start = CoroutineStart.LAZY) {
                try {
                    val exchange = send(sink.announcing(head::complete))
                    head.complete(exchange)
                    exchange
                } finally {
                    head.cancel()
                }
            }
            val verdict = shielded(call) {
                stream.start()
                head.await()
            }
            val isOpened = head.isCompleted
            if (!isOpened) stream.cancel()
            verdict.takeUnless { isOpened } ?: stream.await()
        }

    fun refusedOf(call: Call, failure: Throwable, last: Exchange): Exchange {
        val rejection = failure.rejectionOrNull() ?: return last
        telemetry.rejected(call, rejection.kind.id)
        return Exchange.Failed(CallFailure.Rejected(rejection.kind.id))
    }

    private suspend fun guarded(protection: Policy, call: Call, send: suspend () -> Exchange): Exchange {
        val outcome = attempted { protected(protection, call, send) }
        return outcome.fold(
            onSuccess = { attempt -> attempt.exchange },
            onFailure = { failure -> refusedOf(call, failure, Exchange.Failed(CallFailure.TimedOut)) },
        )
    }

    private suspend fun protected(protection: Policy, call: Call, send: suspend () -> Exchange): Attempt {
        val attempt: suspend () -> Attempt = { Attempt(call, send()) }
        val criticality = call.criticality ?: return protection.execute(attempt)
        return withContext(CallCriticality(criticality)) { protection.execute(attempt) }
    }
}
