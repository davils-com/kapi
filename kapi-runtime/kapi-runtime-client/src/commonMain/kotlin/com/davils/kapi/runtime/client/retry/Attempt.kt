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

import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.Exchange

private const val HASH_FACTOR: Int = 31

/**
 * One attempt of a call under a resilience policy: the result a retry of kontinuity judges with
 * [CallRetry.results] and waits for with [CallRetry.interval].
 *
 * An attempt of a call that is not retryable runs under the policy only when the client marks unserved answers with
 * [com.davils.kapi.runtime.client.ClientSettingsBuilder.unserved]; [isUnserved] then tells whether the server proved it
 * did no work, and [isRepeatable] whether the call may be sent again at all. A filter of a retry of its own checks
 * [isRepeatable] before it asks for another attempt.
 *
 * An attempt is immutable. [toString] shows the call and the exchange, never a credential.
 *
 * @property call the call.
 * @property exchange how the attempt ended.
 * @property isUnserved whether [exchange] is an answer the client's predicate of unserved answers accepted, one that
 * proves the server did no work for the call; `false` for every failure, for every answer of a client without that
 * predicate and when the predicate failed; since 1.4.0.
 * @since 1.0.0
 */
public class Attempt(public val call: Call, public val exchange: Exchange, public val isUnserved: Boolean) {
    /**
     * Whether a retry may send the call once more after this attempt: the call is retryable or the server proved it
     * did no work for it.
     *
     * @since 1.4.0
     */
    public val isRepeatable: Boolean get() = call.isRetryable || isUnserved

    /**
     * Creates an attempt whose exchange is not marked unserved.
     *
     * @param call the call.
     * @param exchange how the attempt ended.
     * @since 1.0.0
     */
    public constructor(call: Call, exchange: Exchange) : this(call = call, exchange = exchange, isUnserved = false)

    override fun equals(other: Any?): Boolean =
        other is Attempt && call == other.call && exchange == other.exchange && isUnserved == other.isUnserved

    override fun hashCode(): Int {
        val parts = call.hashCode() * HASH_FACTOR + exchange.hashCode()
        return parts * HASH_FACTOR + isUnserved.hashCode()
    }

    override fun toString(): String = "Attempt($call, $exchange, isUnserved=$isUnserved)"
}
