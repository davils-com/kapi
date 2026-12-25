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

package com.davils.kapi.runtime.server.problem

/**
 * The codes of the problem details of RFC 9457 a server answers with, in the member `code` of a
 * [Problem][com.davils.kapi.runtime.core.problem.Problem] and of its violations.
 *
 * The codes are stable API: they never change their meaning once released.
 *
 * @since 1.0.0
 */
public object ServerCodes {
    /**
     * A parameter or a body the operation requires is missing; a violation of a 400 problem.
     *
     * @since 1.0.0
     */
    public const val REQUIRED: String = "kapi.server.required"

    /**
     * A parameter or a body is not what the document declares; a violation of a 400 problem.
     *
     * @since 1.0.0
     */
    public const val MALFORMED: String = "kapi.server.malformed"

    /**
     * The request is invalid; the code of a 400 problem with violations.
     *
     * @since 1.0.0
     */
    public const val INVALID: String = "kapi.runtime.problem.invalid"

    /**
     * The media type of the body is not one the operation reads; status 415.
     *
     * @since 1.0.0
     */
    public const val UNSUPPORTED_MEDIA_TYPE: String = "kapi.server.unsupported-media-type"

    /**
     * The content coding of the body is not one the server inflates; status 415.
     *
     * @since 1.0.0
     */
    public const val UNSUPPORTED_ENCODING: String = "kapi.server.unsupported-encoding"

    /**
     * No media type the operation answers with is acceptable to the client; status 406.
     *
     * @since 1.0.0
     */
    public const val NOT_ACCEPTABLE: String = "kapi.server.not-acceptable"

    /**
     * The body is larger than the server reads, or inflates to more; status 413.
     *
     * @since 1.0.0
     */
    public const val TOO_LARGE: String = "kapi.server.too-large"

    /**
     * The body ended before all of it arrived, such as when the connection broke or carried fewer bytes than its
     * `Content-Length` declares; status 400.
     *
     * @since 2.1.0
     */
    public const val INCOMPLETE: String = "kapi.server.incomplete"

    /**
     * The body stalled or arrived slower than the server waits for it by
     * [com.davils.kapi.runtime.server.ServerLimits.maxBodyStall] and
     * [com.davils.kapi.runtime.server.ServerLimits.minBodyRate]; status 408.
     *
     * @since 2.1.0
     */
    public const val TOO_SLOW: String = "kapi.server.too-slow"

    /**
     * The query is longer than the server reads; status 414.
     *
     * @since 1.0.0
     */
    public const val URI_TOO_LONG: String = "kapi.server.uri-too-long"

    /**
     * The header fields are more or longer than the server reads; status 431.
     *
     * @since 1.0.0
     */
    public const val HEADERS_TOO_LARGE: String = "kapi.server.headers-too-large"

    /**
     * The request carries no valid credentials; status 401.
     *
     * @since 1.0.0
     */
    public const val UNAUTHENTICATED: String = "kapi.server.unauthenticated"

    /**
     * The server could not check the credentials of the request or the signature of a delivery, because an
     * [Authorizer][com.davils.kapi.runtime.server.security.Authorizer], a
     * [DeliveryVerifier][com.davils.kapi.runtime.server.webhook.DeliveryVerifier] or what they ask failed; status 503,
     * with a `Retry-After`. The credentials may be valid, so a client keeps them and tries again.
     *
     * @since 2.1.0
     */
    public const val UNAVAILABLE: String = "kapi.server.unavailable"

    /**
     * The caller is known but may not do this; status 403.
     *
     * @since 1.0.0
     */
    public const val FORBIDDEN: String = "kapi.server.forbidden"

    /**
     * A webhook or a callback failed its verification; status 401.
     *
     * @since 1.0.0
     */
    public const val UNVERIFIED: String = "kapi.server.unverified"

    /**
     * A precondition of RFC 9110 §13 failed; status 412.
     *
     * @since 1.0.0
     */
    public const val PRECONDITION_FAILED: String = "kapi.server.precondition-failed"

    /**
     * No range of the request lies inside the representation; status 416.
     *
     * @since 1.0.0
     */
    public const val RANGE_NOT_SATISFIABLE: String = "kapi.server.range-not-satisfiable"

    /**
     * A WebSocket channel was asked for without an upgrade, or with no subprotocol it speaks; status 426 or 400.
     *
     * @since 1.0.0
     */
    public const val UPGRADE_REQUIRED: String = "kapi.server.upgrade-required"

    /**
     * The server failed to answer; status 500, which reveals nothing of the failure.
     *
     * @since 1.0.0
     */
    public const val INTERNAL: String = "kapi.server.internal"

    /**
     * The operation serves as many requests at once as [com.davils.kapi.runtime.server.ServerLimits.maxConcurrentRequests]
     * allows; status 503, with a `Retry-After` of one to three seconds drawn from
     * [com.davils.kapi.runtime.server.ServerSettings.entropy] since 1.3.0, so that refused callers do not return all
     * at once.
     *
     * @since 1.1.0
     */
    public const val OVERLOADED: String = "kapi.server.overloaded"

    /**
     * The caller sent more requests to the operation than the rate limit of the server allows; status 429.
     *
     * @since 1.1.0
     */
    public const val RATE_LIMITED: String = "kapi.server.rate-limited"

    /**
     * The [com.davils.kapi.runtime.server.admission.OperationAdmission] of the server did not admit the request; the
     * status and the header fields are those of its
     * [com.davils.kapi.runtime.server.admission.AdmissionDecision.Rejected].
     *
     * @since 1.3.0
     */
    public const val NOT_ADMITTED: String = "kapi.server.not-admitted"
}
