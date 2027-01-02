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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.server.operation.OperationRateLimit
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.collection.immutableSet
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.nonNegative
import com.davils.kore.core.validation.notBlank
import com.davils.kore.core.validation.positive
import com.davils.kore.core.validation.violation.ViolationCode
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val PATH_MESSAGE: String = "must start with / and hold neither a variable nor a query"

private const val UNSECURED: String = "needs security, since only a secured endpoint refuses a client without a token"

/**
 * Where an endpoint is, whom it lets in and how it treats clients of earlier versions. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class EndpointSettings internal constructor(builder: EndpointSettingsBuilder) : Validatable {
    /**
     * The path of the endpoint.
     *
     * @since 2.3.0
     */
    public val path: String = builder.path

    /**
     * The name of the operation that takes the messages, which telemetry shows and limits are set for. The operations
     * for streams, for the end of a session and for the metadata carry it with `Stream`, `End` and `Metadata`.
     *
     * @since 2.3.0
     */
    public val operation: String = builder.operation

    /**
     * How the endpoint is secured: the alternatives, each with everything it demands. Empty for an endpoint anyone may
     * use.
     *
     * @since 2.3.0
     */
    public val security: List<List<SchemeUse>> = builder.security.map(List<SchemeUse>::immutableList).immutableList()

    /**
     * The metadata for clients without a token, or `null`.
     *
     * @since 2.3.0
     */
    public val resource: ProtectedResource? = builder.resource

    /**
     * The origins of web pages that may use the endpoint besides its own.
     *
     * @since 2.3.0
     */
    public val origins: Set<String> = builder.origins.immutableSet()

    /**
     * The hosts the endpoint answers for, or `null` for the default: any for an endpoint that demands a credential of
     * everyone, else only the names of the machine itself, so that no web page reaches it under a name of its own.
     *
     * @since 2.3.0
     */
    public val hosts: Set<String>? = builder.hosts?.immutableSet()

    /**
     * How many messages a caller may send, or `null`.
     *
     * @since 2.3.0
     */
    public val rateLimit: OperationRateLimit? = builder.rateLimit

    /**
     * How the endpoint treats clients of the versions with a handshake.
     *
     * @since 2.3.0
     */
    public val handshakes: HandshakeMode = builder.handshakes

    /**
     * The limits of the sessions with those clients.
     *
     * @since 2.3.0
     */
    public val sessions: SessionLimits = builder.sessions

    /**
     * Reads the messages, with its limits of depth and size.
     *
     * @since 2.3.0
     */
    public val codecs: Codecs = builder.codecs

    /**
     * How often a stream shows that it is alive, or `null` for the interval of the server.
     *
     * @since 2.3.0
     */
    public val heartbeat: Duration? = builder.heartbeat

    /**
     * How long an answer is waited for before it becomes a stream. A client without a session gets an answer that is
     * there by then as plain JSON, and every later one, or one with progress, as a stream. Zero always streams.
     *
     * @since 2.3.0
     */
    public val streamAfter: Duration = builder.streamAfter

    /**
     * What the calls run in, such as a dispatcher.
     *
     * @since 2.3.0
     */
    public val context: CoroutineContext = builder.context

    override fun ValidationScope.validate() {
        val isPath = path.startsWith('/') && path.none { char -> char in "{}?# " }
        if (!isPath) fail(::path, PATH_MESSAGE, ViolationCode.INVALID)
        notBlank(::operation, operation)
        val isOpen = security.flatten().isEmpty()
        if (resource != null && isOpen) fail(::resource, UNSECURED, ViolationCode.INVALID)
        heartbeat?.let { interval -> positive(::heartbeat, interval) }
        nonNegative(::streamAfter, streamAfter)
        atMost(property = ::streamAfter, value = streamAfter, maximum = MAX_STREAM_AFTER)
    }

    /**
     * Shows where the endpoint is and how it is secured.
     *
     * @return the settings as text.
     * @since 2.3.0
     */
    override fun toString(): String =
        "EndpointSettings(${SafeText.quoted(path)}, security=$security, handshakes=$handshakes, $sessions)"

    /**
     * Holds the ceilings of the settings.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The longest [streamAfter].
         *
         * @since 2.3.0
         */
        public val MAX_STREAM_AFTER: Duration = 30.seconds
    }
}
