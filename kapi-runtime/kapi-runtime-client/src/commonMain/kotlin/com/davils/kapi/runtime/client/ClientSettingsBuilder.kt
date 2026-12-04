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

package com.davils.kapi.runtime.client

import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.Timeout
import com.davils.kapi.runtime.client.dpop.DpopProofs
import com.davils.kapi.runtime.client.pipeline.CallPhase
import com.davils.kapi.runtime.client.pipeline.Interception
import com.davils.kapi.runtime.client.pipeline.Interceptor
import com.davils.kapi.runtime.client.redirect.RedirectPolicy
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.kapi.runtime.core.framing.FramingLimits
import com.davils.kapi.runtime.core.security.Credentials
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.trace.Tracer
import com.davils.konfetti.core.EventBus
import com.davils.kontinuity.policy.Policy
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.TimeSource

/**
 * Configures the [ClientSettings] of an [ApiClient]; every option has a safe default.
 *
 * A builder is not thread-safe; the settings it builds are.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class ClientSettingsBuilder internal constructor(internal val isFollowingRedirects: Boolean) :
    ValidatingBuilder<ClientSettings>() {
    private val added: MutableList<Interception> = mutableListOf()

    private val bound: MutableList<Pair<String, DpopProofs>> = mutableListOf()

    override val subject: String get() = "client settings"

    internal val interceptions: List<Interception> get() = added

    internal val bindings: List<Pair<String, DpopProofs>> get() = bound

    /**
     * The name of the client in telemetry, lower case words joined by a dot, a dash or an underscore; `api` by
     * default.
     *
     * @since 1.0.0
     */
    public var name: String = DEFAULT_NAME
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The URL every path of a call is appended to, such as `https://api.example.com/v1`; empty for a client that only
     * calls destinations.
     *
     * @since 1.0.0
     */
    public var baseUrl: String = ""
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The codecs that write the content of a call and read the content of an answer.
     *
     * @since 1.0.0
     */
    public var codecs: Codecs = Codecs.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The credentials of the security schemes the client meets.
     *
     * @since 1.0.0
     */
    public var credentials: Credentials = Credentials.None
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The policy every URL the client calls or follows must pass; `https` to public hosts by default.
     *
     * @since 1.0.0
     */
    public var destinations: DestinationPolicy = DestinationPolicy.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The largest answer the client reads into memory, in bytes; 16 MiB by default and at most
     * [ClientSettings.HARD_RESPONSE_BYTES].
     *
     * @since 1.0.0
     */
    public var maxResponseBytes: Long = DEFAULT_RESPONSE_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The limits of the lines, records and events of a stream.
     *
     * @since 1.0.0
     */
    public var framing: FramingLimits = FramingLimits.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Header fields to mask when an answer is shown, next to `Authorization`, `Cookie` and the others the runtime
     * core always masks.
     *
     * @since 1.0.0
     */
    public var sensitiveHeaders: Set<String> = emptySet()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The time a call may take unless it sets its own; nothing by default, which leaves it to the engine.
     *
     * @since 1.0.0
     */
    public var timeout: Timeout = Timeout()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The resilience policy of kontinuity a retryable call runs under, such as a retry built with
     * [com.davils.kapi.runtime.client.retry.CallRetry]; `null` by default, which gives every client the default policy
     * of [ClientSettings.resilience] unless [isDefaultResilience] is `false`. With [unserved], a call that is
     * replayable but not idempotent runs under it as well, and is sent again only after an answer [unserved] accepts.
     *
     * @since 1.0.0
     */
    public var resilience: Policy? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Whether a client without its own [resilience] runs its retryable calls under the default policy: a retry of
     * [com.davils.kapi.runtime.client.retry.CallRetry] with three attempts, a jittered exponential backoff and the
     * waits the server asks for, reporting through the meters, the tracer and the event bus of the client. `true` by
     * default; `false` tries every call once.
     *
     * @since 1.1.0
     */
    public var isDefaultResilience: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Marks the answers that prove the server did no work for a call, such as a rejection by its admission before the
     * handler ran; `null` by default, which never sends a call that is not retryable twice, as kapi 1.3 did.
     *
     * With a predicate, a call that is replayable, so it streams no upload and opens no upgrade, but neither idempotent
     * nor keyed runs under [resilience] as well. Its retry may send it again only after an answer the predicate
     * accepts; every other answer and every failure, even one that could not reach the server, ends its attempts at
     * once, so nothing that may have reached a handler is repeated. Such a call is never in flight twice at once, even
     * under a hedge, and an attempt that a stage of the policy cancels, such as a time limiter, ends its attempts as
     * [com.davils.kapi.runtime.client.call.CallFailure.TimedOut], because it may have reached the server. The retry
     * decides whether an accepted answer is worth another attempt:
     * [com.davils.kapi.runtime.client.retry.CallRetry.results] retries those with a transient status, and a filter of
     * its own reads [com.davils.kapi.runtime.client.retry.Attempt.isRepeatable]. A filter that asks for another attempt
     * after an outcome that ends the attempts is answered with that outcome again without a request.
     *
     * The predicate is code of the application: it sees every answer of a call under [resilience], from every
     * coroutine and thread, must be fast and must not suspend. It runs isolated; one that throws accepts nothing, so
     * the call is not sent again. It reads only what a server sent, so it must trust only answers of a server the
     * client trusts, such as a header that the edge in front of the server strips from every response of a handler.
     *
     * @since 1.4.0
     */
    public var unserved: ((Exchange.Answered) -> Boolean)? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The policy of kontinuity every call runs under, idempotent or not, such as a circuit breaker built with
     * [com.davils.kapi.runtime.client.retry.CallProtection], a bulkhead or a rate limiter; `null` by default, which
     * gives every client the default protection of [ClientSettings.protection] unless [isDefaultProtection] is
     * `false`. A non-idempotent call runs under it as well, so it must never hold a retry: retries belong in
     * [resilience], which only retryable calls and, with [unserved], replayable ones run under. Every attempt of a
     * retried call passes the protection again.
     *
     * @since 1.2.0
     */
    public var protection: Policy? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Whether a client without its own [protection] runs every call under the default protection: a circuit breaker of
     * [com.davils.kapi.runtime.client.retry.CallProtection] that stops sending calls once half of the recent ones could
     * not reach the server, timed out or ended with a server error, reporting through the meters, the tracer and the
     * event bus of the client. A call the open breaker refuses ends as
     * [com.davils.kapi.runtime.client.call.CallFailure.Rejected]. `true` by default; `false` sends every call.
     *
     * @since 1.2.0
     */
    public var isDefaultProtection: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The redirects the client follows itself; `null` by default, which hands a redirect to the caller as an answer.
     *
     * @since 1.0.0
     */
    public var redirects: RedirectPolicy? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The registry of kollect the client counts and times its calls in, or `null`.
     *
     * @since 1.0.0
     */
    public var meters: MeterRegistry? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The tracer of kollect that opens a client span for every call.
     *
     * @since 1.0.0
     */
    public var tracer: Tracer = Tracer.None
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The event bus of konfetti the client reports retries, redirects, refreshes and resumed streams on, or `null`.
     *
     * @since 1.0.0
     */
    public var events: EventBus? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The time source of the durations the client measures.
     *
     * @since 1.0.0
     */
    public var timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Adds [interceptor] to [phase] under [name], after the interceptors already added to it.
     *
     * @param phase the phase.
     * @param name the name, unique in the client.
     * @param interceptor the interceptor.
     * @since 1.0.0
     */
    public fun intercept(phase: CallPhase, name: String, interceptor: Interceptor) {
        checkOpen()
        added += Interception(phase, name, interceptor)
    }

    /**
     * Binds the bearer tokens of the scheme [scheme] to the DPoP key of [proofs] by RFC 9449: every request that
     * carries such a token sends it as `Authorization: DPoP` with a fresh proof.
     *
     * @param scheme the name of the scheme.
     * @param proofs the proofs of the key the tokens are bound to.
     * @since 1.0.0
     */
    public fun dpop(scheme: String, proofs: DpopProofs) {
        checkOpen()
        bound += scheme to proofs
    }

    override fun assemble(): ClientSettings = ClientSettings(this)

    /**
     * The defaults of the settings.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The name of a client the application does not name.
         *
         * @since 1.0.0
         */
        public const val DEFAULT_NAME: String = "api"

        /**
         * The largest answer a client reads unless configured otherwise: 16 MiB.
         *
         * @since 1.0.0
         */
        public const val DEFAULT_RESPONSE_BYTES: Long = 16L * 1_024 * 1_024
    }
}
