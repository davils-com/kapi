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

import com.davils.kapi.mcp.server.internal.lasting
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.positive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/**
 * How many sessions an endpoint keeps, how long, and how much of each a client can take up again after its connection
 * broke. Immutable.
 *
 * @since 2.3.0
 */
public class SessionLimits internal constructor(builder: SessionLimitsBuilder) : Validatable {
    /**
     * The most sessions at once. A handshake past it is refused.
     *
     * @since 2.3.0
     */
    public val maxSessions: Int = builder.maxSessions

    /**
     * The most sessions of one principal at once. Callers nobody authenticated only share [maxSessions].
     *
     * @since 2.3.0
     */
    public val maxSessionsPerPrincipal: Int = builder.maxSessionsPerPrincipal

    /**
     * The most requests of one session that are open at once, those that wait for an answer of the user included. A
     * request past it is refused.
     *
     * @since 2.3.0
     */
    public val maxRequests: Int = builder.maxRequests

    /**
     * How long a session without any request, running call or open stream is kept.
     *
     * @since 2.3.0
     */
    public val maxIdle: Duration = builder.maxIdle

    /**
     * The most messages of one answer that are kept while its client is slow or gone. The oldest are dropped first and
     * never the result.
     *
     * @since 2.3.0
     */
    public val maxEvents: Int = builder.maxEvents

    /**
     * The most characters of finished answers a session keeps for a client that comes back for them.
     *
     * @since 2.3.0
     */
    public val maxReplayLength: Int = builder.maxReplayLength

    /**
     * The longest one request of an authenticated caller listens to the stream of its session. The client has to ask
     * again then, which shows that its token still holds; without it a stream would outlive the token that opened it.
     * [Duration.INFINITE] for no end. Callers nobody authenticated listen as long as they like.
     *
     * @since 2.3.0
     */
    public val maxListening: Duration = builder.maxListening

    override fun ValidationScope.validate() {
        inRange(::maxSessions, maxSessions, 1..MAX_SESSIONS)
        inRange(::maxSessionsPerPrincipal, maxSessionsPerPrincipal, 1..MAX_SESSIONS)
        inRange(::maxRequests, maxRequests, 1..MAX_REQUESTS)
        positive(::maxIdle, maxIdle)
        atMost(property = ::maxIdle, value = maxIdle, maximum = MAX_IDLE)
        inRange(::maxEvents, maxEvents, 1..MAX_EVENTS)
        inRange(::maxReplayLength, maxReplayLength, 0..MAX_REPLAY_LENGTH)
        lasting(::maxListening, maxListening)
    }

    /**
     * Shows the limits.
     *
     * @return the limits as text.
     * @since 2.3.0
     */
    override fun toString(): String = "SessionLimits(maxSessions=$maxSessions, " +
        "maxSessionsPerPrincipal=$maxSessionsPerPrincipal, maxRequests=$maxRequests, maxIdle=$maxIdle, " +
        "maxEvents=$maxEvents, maxReplayLength=$maxReplayLength, maxListening=$maxListening)"

    /**
     * Holds the ceilings of the limits.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The most sessions, whatever is configured.
         *
         * @since 2.3.0
         */
        public const val MAX_SESSIONS: Int = 1_000_000

        /**
         * The most open requests of one session, whatever is configured.
         *
         * @since 2.3.0
         */
        public const val MAX_REQUESTS: Int = 10_000

        /**
         * The most messages of one answer, whatever is configured.
         *
         * @since 2.3.0
         */
        public const val MAX_EVENTS: Int = 10_000

        /**
         * The most characters to come back for, whatever is configured.
         *
         * @since 2.3.0
         */
        public const val MAX_REPLAY_LENGTH: Int = 64 * 1_024 * 1_024

        /**
         * The longest [maxIdle].
         *
         * @since 2.3.0
         */
        public val MAX_IDLE: Duration = 7.days
    }
}
