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

package com.davils.kapi.mcp.server

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.server.internal.lasting
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.nonNegative
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * How a server tells its clients that a list or a resource changed.
 *
 * A client learns about the lists as its caller sees them, and about a resource only if the caller sees it and the
 * resource tells of its changes, see [com.davils.kapi.mcp.core.resource.Resource.updates]. Immutable.
 *
 * @since 2.3.0
 */
public class SubscriptionSettings internal constructor(builder: SubscriptionSettingsBuilder) : Validatable {
    /**
     * Whether the server tells of changes at all.
     *
     * @since 2.3.0
     */
    public val isEnabled: Boolean = builder.isEnabled

    /**
     * The most clients of the version 2026-07-28 that listen at once. The subscriptions of older clients belong to
     * their session.
     *
     * @since 2.3.0
     */
    public val maxListeners: Int = builder.maxListeners

    /**
     * The most of them for one principal. Callers nobody authenticated only share [maxListeners].
     *
     * @since 2.3.0
     */
    public val maxListenersPerPrincipal: Int = builder.maxListenersPerPrincipal

    /**
     * The most resources one client is told about, and the most tasks.
     *
     * @since 2.3.0
     */
    public val maxResources: Int = builder.maxResources

    /**
     * How long the server waits after it told of a change before it tells of the next one of the same list or
     * resource. What changes meanwhile is told once.
     *
     * @since 2.3.0
     */
    public val interval: Duration = builder.interval

    /**
     * The longest one request of an authenticated caller listens. The client has to ask again then, which shows that
     * its token still holds; without it a stream would outlive the token that opened it. [Duration.INFINITE] for no
     * end. Callers nobody authenticated, such as a program on the same machine, listen as long as they like.
     *
     * @since 2.3.0
     */
    public val maxListening: Duration = builder.maxListening

    override fun ValidationScope.validate() {
        inRange(::maxListeners, maxListeners, 1..MAX_LISTENERS)
        inRange(::maxListenersPerPrincipal, maxListenersPerPrincipal, 1..MAX_LISTENERS)
        inRange(::maxResources, maxResources, 0..ContributionLimits.MAX_ENTRIES)
        nonNegative(::interval, interval)
        atMost(property = ::interval, value = interval, maximum = MAX_INTERVAL)
        lasting(::maxListening, maxListening)
    }

    /**
     * Shows the settings.
     *
     * @return the settings as text.
     * @since 2.3.0
     */
    override fun toString(): String = "SubscriptionSettings(isEnabled=$isEnabled, maxListeners=$maxListeners, " +
        "maxListenersPerPrincipal=$maxListenersPerPrincipal, maxResources=$maxResources, interval=$interval, " +
        "maxListening=$maxListening)"

    /**
     * Holds the ceilings of the settings.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The most listeners, whatever is configured.
         *
         * @since 2.3.0
         */
        public const val MAX_LISTENERS: Int = 1_000_000

        /**
         * The longest [interval].
         *
         * @since 2.3.0
         */
        public val MAX_INTERVAL: Duration = 1.hours
    }
}
