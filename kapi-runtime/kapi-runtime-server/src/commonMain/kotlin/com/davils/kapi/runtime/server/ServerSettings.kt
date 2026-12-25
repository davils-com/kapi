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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.runtime.server

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.header.FieldSyntax
import com.davils.kapi.runtime.server.admission.OperationAdmission
import com.davils.kapi.runtime.server.internal.Origins
import com.davils.kapi.runtime.server.problem.ProblemSettings
import com.davils.kapi.runtime.server.security.Authorizer
import com.davils.kapi.runtime.server.telemetry.TelemetrySettings
import com.davils.kapi.runtime.server.webhook.DeliveryVerifier
import com.davils.konnect.internetprotocol.network.IpNetwork
import com.davils.kontinuity.ratelimiter.RateLimiterConfig
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.random.Entropy
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.kheck.Logger
import kotlin.time.Clock
import kotlin.time.Duration

private const val MOST_REALM_LENGTH: Int = 256

/**
 * The settings of a server that [Kapi] installs: its codecs, its limits, its problems, its authorizers, its verifier
 * of deliveries, its telemetry, its realm and its clock.
 *
 * The settings are immutable and safe to share between threads.
 *
 * @since 1.0.0
 */
public class ServerSettings internal constructor(builder: ServerSettingsBuilder) : Validatable {
    /**
     * The codecs that read bodies and write replies.
     *
     * @since 1.0.0
     */
    public val codecs: Codecs = builder.codecs

    /**
     * The limits of requests.
     *
     * @since 1.0.0
     */
    public val limits: ServerLimits = builder.limits

    /**
     * How problems are written.
     *
     * @since 1.0.0
     */
    public val problems: ProblemSettings = builder.problems

    /**
     * The authorizers by the names of their security schemes.
     *
     * @since 1.0.0
     */
    public val authorizers: Map<String, Authorizer> = builder.authorizers.toMap()

    /**
     * The verifier of webhooks and callbacks, or `null` to refuse every delivery whose operation declares no
     * security.
     *
     * @since 1.0.0
     */
    public val verifier: DeliveryVerifier? = builder.verifier

    /**
     * Where the server reports.
     *
     * @since 1.0.0
     */
    public val telemetry: TelemetrySettings = builder.telemetry

    /**
     * The realm of the challenges of `WWW-Authenticate`; `api` by default.
     *
     * @since 1.0.0
     */
    public val realm: String = builder.realm

    /**
     * The names of further header fields to mask besides the credentials every server masks and the fields of the
     * API keys an operation or a channel asks for.
     *
     * @since 1.0.0
     */
    public val sensitiveHeaders: Set<String> = builder.sensitiveHeaders.toSet()

    /**
     * The origins whose pages may open a channel besides the origin of the server itself, or `null` to ask only
     * channels a browser would authenticate by itself; `null` by default.
     *
     * A browser lets every page open a WebSocket anywhere, and sends the cookies, the Basic credentials and the client
     * certificate it holds for the server along. A handshake whose `Origin` is neither the server itself nor allowed is
     * therefore refused with 403 (Forbidden) before its credentials are checked, as RFC 6455 §10.2 recommends: on
     * every channel when this set is given, and otherwise on those whose security has a scheme of such credentials. A
     * handshake without an `Origin`, as from a client that is no browser, passes. The origin of the server is the host
     * and port of `Host`; behind a proxy that rewrites it, name the public origin here.
     *
     * An origin is written as a browser sends it, in lower case, such as `https://app.example.com` or
     * `http://localhost:3000`; `null` as a text stands for opaque origins and `*` for every origin.
     *
     * @since 2.1.0
     */
    public val allowedOrigins: Set<String>? = builder.allowedOrigins?.toSet()

    /**
     * The clock of HTTP-dates with two-digit years.
     *
     * @since 1.0.0
     */
    public val clock: Clock = builder.clock

    /**
     * The rate limit of one caller per operation, or `null` for none; set by [ServerSettingsBuilder.rateLimit].
     *
     * @since 1.1.0
     */
    public val rateLimit: RateLimiterConfig? = builder.rateLimit

    /**
     * How many credentials and webhook signatures of one address may fail per period before the server refuses further
     * ones with `429 Too Many Requests` without checking them, or `null` for no limit; [rateLimit] by default, set by
     * [ServerSettingsBuilder.authenticationLimit].
     *
     * @since 2.1.0
     */
    public val authenticationLimit: RateLimiterConfig? = builder.authenticationLimit

    /**
     * The networks of the proxies in front of the server whose `X-Forwarded-For` it believes, such as
     * `setOf(IpNetwork.parse("10.0.0.0/24"))`; empty by default, which believes nobody.
     *
     * The address of the client is read from the end of the field, where each proxy adds the address it was called
     * from: past every address of a trusted proxy, up to the first address that is none. What a client writes into the
     * field itself therefore never counts, and a request that comes from another address keeps the address of its
     * connection. Name only proxies that add to the field or replace it, and no network clients call from. The address
     * becomes [Peer.clientAddress][com.davils.kapi.runtime.server.request.Peer.clientAddress], by which the rate limits
     * count callers without a principal. A proxy that uses another field, such as `Forwarded`, needs
     * [PeerAttributes.clientAddress].
     *
     * @since 2.1.0
     */
    public val trustedProxies: Set<IpNetwork> = builder.trustedProxies.toSet()

    /**
     * The admission every request of an operation passes before its body is read, or `null` to admit every request;
     * set by [ServerSettingsBuilder.admission].
     *
     * @since 1.3.0
     */
    public val admission: OperationAdmission? = builder.admission

    /**
     * The source of the random waits the server asks refused callers for, such as the `Retry-After` of
     * [com.davils.kapi.runtime.server.problem.ServerCodes.OVERLOADED]; the secure randomness of the platform by
     * default. A test may pass a predictable source; a source that fails is contained and the shortest wait is asked
     * for instead.
     *
     * @since 1.3.0
     */
    public val entropy: Entropy = builder.entropy

    /**
     * The logger of kore-kheck the server writes to, below its child `server`; [Logger.None] by default, which writes
     * nothing.
     *
     * The server logs only what an operator acts on, never a request that is served: a request its admission refuses,
     * as by `x-kapi-criticality`, one a rate limit refuses, one refused because the server serves as many requests as
     * it may at once, one whose caller or whose signature it cannot authorize, one whose credentials it could not
     * check, one that is not what the document declares or breaks a limit, a stream that wrote nothing for too long, a
     * client that left before its reply was written, and a handler that fails unexpectedly. A record that repeats is
     * written at its first, second, fourth and every further power-of-two occurrence in one operation and by one
     * status, code or type of failure, with the count as `kapi.occurrences`. Messages are constant sentences; the
     * operation, the status, the problem code and the type of a failure appear as fields. No record ever shows a body,
     * a credential, a token, a parameter value, the message of a failure or a header such as `Authorization`, `Cookie`
     * or a signature. A logger that throws writes nothing and never changes the reply.
     *
     * @since 2.0.0
     */
    public val logger: Logger = builder.logger

    /**
     * The time between two heartbeat comments of server-sent events that name none of their own, or
     * [Duration.INFINITE] for none; 15 seconds by default.
     *
     * A heartbeat keeps a quiet stream open at proxies, and shows the server that a client left.
     *
     * @since 2.1.0
     */
    public val heartbeat: Duration = builder.heartbeat

    override fun ValidationScope.validate() {
        if (!heartbeat.isPositive()) fail(::heartbeat, "must be positive", ServerViolationCodes.DURATION_INVALID)
        val isRealm = realm.length in 1..MOST_REALM_LENGTH && realm.all { char -> char in ' '..'~' && char != '"' }
        if (!isRealm) {
            fail(::realm, "must be printable ASCII without quotes", ServerViolationCodes.REALM_INVALID)
        }
        if (!allowedOrigins.orEmpty().all(Origins::isValid)) {
            fail(::allowedOrigins, "must be origins in lower case without a path", ServerViolationCodes.ORIGIN_INVALID)
        }
        if (!authorizers.keys.all(FieldSyntax::isToken)) {
            fail(::authorizers, "must be keyed by the names of schemes", ServerViolationCodes.SCHEME_INVALID)
        }
    }

    @OptIn(DavilsInternal::class)
    override fun toString(): String = "ServerSettings(realm=${SafeText.text(realm)}, $limits, " +
        "schemes=${authorizers.keys.map(SafeText::text)}, verifier=${verifier != null}, " +
        "admission=${admission != null}, $telemetry)"
}
