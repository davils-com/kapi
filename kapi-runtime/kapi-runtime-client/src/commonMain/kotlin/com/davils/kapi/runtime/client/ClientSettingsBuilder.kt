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
import com.davils.kapi.runtime.core.codec.CodecsBuilder
import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.kapi.runtime.core.framing.FramingLimits
import com.davils.kapi.runtime.core.security.Credentials
import com.davils.kapi.runtime.core.security.CredentialsBuilder
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.trace.Tracer
import com.davils.konfetti.core.EventBus
import com.davils.kontinuity.policy.Policy
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.kheck.Logger
import kotlin.time.TimeSource
import com.davils.kapi.runtime.core.codec.codecs as codecsOf
import com.davils.kapi.runtime.core.security.credentials as credentialsOf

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
    override val subject: String get() = "client settings"

    internal val interceptions: List<Interception>
        field = mutableListOf()

    internal val bindings: List<Pair<String, DpopProofs>>
        field = mutableListOf()

    /**
     * The name of the client in telemetry, lower case words joined by a dot, a dash or an underscore; `api` by
     * default. The default resilience and protection carry it in their names, such as `kapi-client-breaker.api`, so
     * clients that share a meter registry or an event bus need names of their own to be told apart.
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
     * An answer that a codec reads also keeps the
     * [maxContentBytes][com.davils.kapi.runtime.core.codec.CodecsBuilder.maxContentBytes] of [codecs], 16 MiB by
     * default: raise both for larger ones.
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
     * Header fields to mask when an answer is shown and to leave behind when a redirect leads to another origin, next
     * to `Authorization`, `Cookie` and the others that always count as sensitive.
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
     * [Timeout.request] bounds the whole call, its retries and the pauses a server asks for included.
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
     * Assign it, `resilience = resilience("payments") { … }`: the function of kontinuity alone builds a policy that
     * nothing uses.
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
     * [com.davils.kapi.runtime.client.call.CallFailure.Rejected]. A stream is a call as well, and is judged by the
     * head of its answer. `true` by default; `false` sends every call.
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
     * The content codings the client accepts in answers, in order of preference; none by default, which leaves the
     * coding of answers to the `HttpClient` of the application.
     *
     * With codings, the client asks for them in `Accept-Encoding` unless a call names its own, and decodes an answer in
     * one of them with kompress on every target before it reads it: the coded content counts against
     * [maxResponseBytes] and so does the decoded content, so a small bomb ends as
     * [com.davils.kapi.runtime.client.call.CallFailure.TooLarge], and content that is not what its coding says ends as
     * [com.davils.kapi.runtime.client.call.CallFailure.Encoding]. An answer without content, such as one to `HEAD` or
     * a 304, has nothing to decode, and a 206 holds a part of the coded bytes and is handed out as it came; a call with
     * a `Range` asks for `identity` unless it names its own `Accept-Encoding`.
     *
     * A stream asks for `identity` instead, unless its call names its own `Accept-Encoding`, because the decoder hands
     * out content only once it read 4 MiB of coded bytes ahead or the content ended, which would hold back the events
     * of a live stream. A stream a server codes all the same is decoded that way, bounded by the ratio and the window
     * that kompress allows. A decoded answer carries no `Content-Length`, which would count the coded bytes. Do not
     * install the `ContentEncoding` plugin of Ktor beside it; an answer is decoded once.
     *
     * @since 2.0.0
     */
    public var contentCodings: List<ContentCoding> = emptyList()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The content coding the client writes the bodies of its calls in, with `Content-Encoding`; `null` by default,
     * which sends them as they are. Only a server that accepts the coding should be sent coded bodies; an upload that
     * streams is never coded.
     *
     * @since 2.0.0
     */
    public var requestCoding: ContentCoding? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The logger of kore-kheck the client writes to, below its child `client`; [Logger.None] by default, which writes
     * nothing.
     *
     * The client logs only what an operator acts on, never a call that succeeds: a retried attempt, a call the
     * protection refuses, a stream that ends before its last event, and the transitions of the circuit breaker of the
     * default protection, below the child `resilience`. A record that repeats is written at its first, second, fourth
     * and every further power-of-two occurrence, with the count as `kapi.occurrences`. Messages are constant
     * sentences; the API and the operation appear as fields. No record ever shows a body, a credential, a token, a URL
     * with its query or a header such as `Authorization`, `Cookie` or a signature. A logger that throws writes nothing
     * and never changes the outcome of a call.
     *
     * @since 2.0.0
     */
    public var logger: Logger = Logger.None
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Builds the codecs with [configure] and sets them, so `codecs { … }` and `codecs = codecs { … }`
     * do the same.
     *
     * [configure] starts from the defaults; a later call or assignment replaces what an earlier one set.
     *
     * @param configure changes the codecs from their defaults.
     * @return the codecs that were set.
     * @throws com.davils.kore.core.validation.report.ValidationException if a limit is out of range.
     * @since 2.1.0
     */
    @IgnorableReturnValue
    public fun codecs(configure: CodecsBuilder.() -> Unit): Codecs {
        codecs = codecsOf(configure)
        return codecs
    }

    /**
     * Builds the credentials with [configure] and sets them, so `credentials { … }` and
     * `credentials = credentials { … }` do the same.
     *
     * [configure] starts from the defaults; a later call or assignment replaces what an earlier one set.
     *
     * @param configure changes the credentials from their defaults.
     * @return the credentials that were set.
     * @throws com.davils.kore.core.validation.report.ValidationException if a scheme is blank or named twice.
     * @since 2.1.0
     */
    @IgnorableReturnValue
    public fun credentials(configure: CredentialsBuilder.() -> Unit): Credentials {
        credentials = credentialsOf(configure)
        return credentials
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
        interceptions += Interception(phase, name, interceptor)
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
        bindings += scheme to proofs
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
