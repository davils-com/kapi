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

package com.davils.kapi.runtime.server

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.codec.CodecsBuilder
import com.davils.kapi.runtime.server.admission.OperationAdmission
import com.davils.kapi.runtime.server.problem.ProblemSettings
import com.davils.kapi.runtime.server.problem.ProblemSettingsBuilder
import com.davils.kapi.runtime.server.security.Authorizer
import com.davils.kapi.runtime.server.telemetry.TelemetrySettings
import com.davils.kapi.runtime.server.telemetry.TelemetrySettingsBuilder
import com.davils.kapi.runtime.server.webhook.DeliveryVerifier
import com.davils.konnect.internetprotocol.network.IpNetwork
import com.davils.kontinuity.ratelimiter.RateLimiterConfig
import com.davils.kontinuity.ratelimiter.rateLimiterConfig
import com.davils.kontinuity.ratelimiter.tokenBucket
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.core.random.Entropy
import com.davils.kore.core.random.SecureEntropy
import com.davils.kore.kheck.Logger
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import com.davils.kapi.runtime.core.codec.codecs as codecsOf

/**
 * Configures the [ServerSettings] of `install(Kapi) { … }`.
 *
 * A builder is not thread-safe; the settings it builds are.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class ServerSettingsBuilder internal constructor() : ValidatingBuilder<ServerSettings>() {
    override val subject: String get() = "server settings"

    /**
     * See [ServerSettings.codecs]; the built-in codecs by default.
     *
     * @since 1.0.0
     */
    public var codecs: Codecs = Codecs.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerSettings.verifier].
     *
     * @since 1.0.0
     */
    public var verifier: DeliveryVerifier? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerSettings.realm].
     *
     * @since 1.0.0
     */
    public var realm: String = DEFAULT_REALM
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerSettings.sensitiveHeaders].
     *
     * @since 1.0.0
     */
    public var sensitiveHeaders: Set<String> = emptySet()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerSettings.allowedOrigins].
     *
     * @since 2.1.0
     */
    public var allowedOrigins: Set<String>? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerSettings.clock].
     *
     * @since 1.0.0
     */
    public var clock: Clock = Clock.System
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerSettings.entropy]; the secure randomness of the platform by default.
     *
     * @since 1.3.0
     */
    public var entropy: Entropy = SecureEntropy
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerSettings.logger]; [Logger.None] by default, which writes nothing.
     *
     * @since 2.0.0
     */
    public var logger: Logger = Logger.None
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerSettings.heartbeat]; 15 seconds by default, and [Duration.INFINITE] for none.
     *
     * @since 2.1.0
     */
    public var heartbeat: Duration = DEFAULT_HEARTBEAT
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerSettings.trustedProxies]; empty by default, which believes no forwarding header.
     *
     * @since 2.1.0
     */
    public var trustedProxies: Set<IpNetwork> = emptySet()
        set(value) {
            checkOpen()
            field = value
        }

    internal var admission: OperationAdmission? = null
        private set

    internal var limits: ServerLimits = ServerLimits.Default
        private set

    internal var rateLimit: RateLimiterConfig? = null
        private set

    private var ownAuthenticationLimit: RateLimiterConfig? = null

    private var isAuthenticationLimitOwn: Boolean = false

    internal val authenticationLimit: RateLimiterConfig?
        get() = ownAuthenticationLimit ?: rateLimit.takeUnless { isAuthenticationLimitOwn }

    internal var problems: ProblemSettings = ProblemSettings.Default
        private set

    internal var telemetry: TelemetrySettings = TelemetrySettings.None
        private set

    internal val authorizers: MutableMap<String, Authorizer> = linkedMapOf()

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
     * Changes the limits of requests from their defaults; see [ServerSettings.limits].
     *
     * @param configure changes the limits.
     * @throws com.davils.kore.core.validation.report.ValidationException if a limit is out of range.
     * @since 1.0.0
     */
    public fun limits(configure: ServerLimitsBuilder.() -> Unit) {
        checkOpen()
        val builder = ServerLimitsBuilder()
        builder.configure()
        limits = builder.build()
    }

    /**
     * Limits how many requests one caller sends to one operation, such as `rateLimit(requests = 100, per = 1.minutes)`;
     * see [ServerSettings.rateLimit].
     *
     * A caller is its principal once authorized, by its id, its kind and its tenant and together with every other
     * principal of the request, or else the address of its peer, of which an IPv6 address counts by its /64 network. A
     * request over the limit is answered at once with `429 Too Many Requests`, the code
     * [com.davils.kapi.runtime.server.problem.ServerCodes.RATE_LIMITED] and a `Retry-After` of the period; at most
     * 10,000 callers per operation are counted at once, and the requests of a new caller are refused while every
     * counted caller sent one within the period, so a flood of callers cannot lift the limit. A request is counted once
     * it is authorized; [authenticationLimit] limits the ones whose credentials fail.
     *
     * Behind a reverse proxy or a load balancer the address of the peer is the one of the proxy, so all callers without
     * a principal share one budget and one of them can use it up for all others. Name the proxies in [trustedProxies]
     * to count each client by the address the proxy names. A load balancer on the level of TCP passes no address in a
     * header; let it speak the PROXY protocol and hand the address over as [PeerAttributes.clientAddress], or limit
     * callers without a principal at the load balancer.
     *
     * @param requests the requests one caller may send per period, 1 to 1,000,000.
     * @param per the period, positive and at most one day.
     * @throws com.davils.kore.core.validation.report.ValidationException if [requests] or [per] is out of range.
     * @since 1.1.0
     */
    public fun rateLimit(requests: Int, per: Duration) {
        checkOpen()
        rateLimit = limitOf(requests, per)
    }

    /**
     * Limits how many credentials and webhook signatures of one address may fail, over all operations and channels of
     * the server, so that passwords and keys cannot be guessed at any speed; the numbers of [rateLimit] by default, and
     * no limit without one.
     *
     * Only an attempt that failed counts. An address over the limit is answered with `429 Too Many Requests`, the code
     * [com.davils.kapi.runtime.server.problem.ServerCodes.RATE_LIMITED] and the `Retry-After` of its next attempt
     * before any credential is checked, a valid one included; a request without credentials is not affected. The
     * address is the one of the client: behind a proxy or gateway that is not among the [trustedProxies]
     * it is the one of the proxy, so all callers behind it share it. Name the proxy there, raise the limit, or turn it
     * off and limit failed attempts at the proxy.
     *
     * @param failures the attempts of one address that may fail per period, 1 to 1,000,000, or `null` for no limit.
     * @param per the period, positive and at most one day; 1 minute by default.
     * @throws com.davils.kore.core.validation.report.ValidationException if [failures] or [per] is out of range.
     * @since 2.1.0
     */
    public fun authenticationLimit(failures: Int?, per: Duration = 1.minutes) {
        checkOpen()
        ownAuthenticationLimit = failures?.let { count -> limitOf(count, per) }
        isAuthenticationLimitOwn = true
    }

    private fun limitOf(count: Int, per: Duration): RateLimiterConfig = rateLimiterConfig {
        limitForPeriod = count
        limitRefreshPeriod = per
        timeout = Duration.ZERO
        algorithm = tokenBucket(burst = count)
    }

    /**
     * Lets [admission] decide about every request of an operation before its body is read; see
     * [ServerSettings.admission] and [OperationAdmission]. A later call replaces the admission.
     *
     * @param admission the admission, such as an adaptive concurrency limit of the application.
     * @since 1.3.0
     */
    public fun admission(admission: OperationAdmission) {
        checkOpen()
        this.admission = admission
    }

    /**
     * Changes how problems are written; see [ServerSettings.problems].
     *
     * @param configure changes the settings.
     * @throws com.davils.kore.core.validation.report.ValidationException if a setting is invalid.
     * @since 1.0.0
     */
    public fun problems(configure: ProblemSettingsBuilder.() -> Unit) {
        checkOpen()
        val builder = ProblemSettingsBuilder()
        builder.configure()
        problems = builder.build()
    }

    /**
     * Sets where the server reports; see [ServerSettings.telemetry].
     *
     * @param configure sets the tracer, the meters and the events.
     * @since 1.0.0
     */
    public fun telemetry(configure: TelemetrySettingsBuilder.() -> Unit) {
        checkOpen()
        val builder = TelemetrySettingsBuilder()
        builder.configure()
        telemetry = builder.build()
    }

    /**
     * Authorizes the security scheme [scheme] with [authorizer]; a later call for the same scheme replaces it.
     *
     * @param scheme the name of the scheme in the document, such as `oauth`.
     * @param authorizer the authorizer.
     * @since 1.0.0
     */
    public fun authorizer(scheme: String, authorizer: Authorizer) {
        checkOpen()
        authorizers[scheme] = authorizer
    }

    override fun assemble(): ServerSettings = ServerSettings(this)

    private companion object {
        const val DEFAULT_REALM: String = "api"

        val DEFAULT_HEARTBEAT: Duration = 15.seconds
    }
}
