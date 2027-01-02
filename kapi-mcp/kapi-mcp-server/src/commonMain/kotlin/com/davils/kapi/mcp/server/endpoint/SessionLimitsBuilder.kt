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

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private const val DEFAULT_SESSIONS: Int = 1_000

private const val DEFAULT_SESSIONS_PER_PRINCIPAL: Int = 32

private const val DEFAULT_REQUESTS: Int = 64

private const val DEFAULT_EVENTS: Int = 256

private const val DEFAULT_REPLAY_LENGTH: Int = 1_024 * 1_024

/**
 * Declares [SessionLimits]. Not thread-safe; the limits it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class SessionLimitsBuilder internal constructor() : ValidatingBuilder<SessionLimits>() {
    override val subject: String get() = "session limits"

    /**
     * See [SessionLimits.maxSessions]; 1,000 by default.
     *
     * @since 2.3.0
     */
    public var maxSessions: Int = DEFAULT_SESSIONS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SessionLimits.maxSessionsPerPrincipal]; 32 by default.
     *
     * @since 2.3.0
     */
    public var maxSessionsPerPrincipal: Int = DEFAULT_SESSIONS_PER_PRINCIPAL
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SessionLimits.maxRequests]; 64 by default.
     *
     * @since 2.3.0
     */
    public var maxRequests: Int = DEFAULT_REQUESTS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SessionLimits.maxIdle]; 30 minutes by default.
     *
     * @since 2.3.0
     */
    public var maxIdle: Duration = 30.minutes
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SessionLimits.maxEvents]; 256 by default.
     *
     * @since 2.3.0
     */
    public var maxEvents: Int = DEFAULT_EVENTS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SessionLimits.maxReplayLength]; 1,048,576 by default.
     *
     * @since 2.3.0
     */
    public var maxReplayLength: Int = DEFAULT_REPLAY_LENGTH
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SessionLimits.maxListening]; one hour by default.
     *
     * @since 2.3.0
     */
    public var maxListening: Duration = 1.hours
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): SessionLimits = SessionLimits(this)
}
