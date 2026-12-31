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

package com.davils.kapi.mcp.client.listening

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.inRange
import com.davils.kore.core.validation.nonNegative
import com.davils.kore.core.validation.positive
import com.davils.kore.core.validation.violation.ViolationCode
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/**
 * How a connection listens to what a server says by itself. It listens only while somebody wants to know, and
 * everybody who does shares one subscription at the server. Immutable.
 *
 * @since 2.3.0
 */
public class ListeningSettings internal constructor(builder: ListeningSettingsBuilder) : Validatable {
    /**
     * Whether the connection listens at all.
     *
     * @since 2.3.0
     */
    public val isEnabled: Boolean = builder.isEnabled

    /**
     * The most resources the connection listens to at once. Whoever asks for one more is told that it does not work.
     *
     * @since 2.3.0
     */
    public val maxResources: Int = builder.maxResources

    /**
     * How long the connection waits after a change for more of them, so that a burst is told once.
     *
     * @since 2.3.0
     */
    public val settle: Duration = builder.settle

    /**
     * How long the connection waits before it tries to hear the server again after the first interruption. Every
     * further one doubles the time.
     *
     * @since 2.3.0
     */
    public val minPause: Duration = builder.minPause

    /**
     * The longest time between two attempts to hear the server again.
     *
     * @since 2.3.0
     */
    public val maxPause: Duration = builder.maxPause

    /**
     * How long one subscription lasts. The connection then makes a new one and takes everything it knew for outdated,
     * so nothing stays outdated for longer than that if the network loses the stream without a word.
     *
     * @since 2.3.0
     */
    public val maxAge: Duration = builder.maxAge

    override fun ValidationScope.validate() {
        inRange(::maxResources, maxResources, 0..ContributionLimits.MAX_ENTRIES)
        nonNegative(::settle, settle)
        atMost(property = ::settle, value = settle, maximum = MAX_SETTLE)
        positive(::minPause, minPause)
        if (maxPause < minPause) fail(::maxPause, "must be at least the shortest", ViolationCode.OUT_OF_RANGE)
        positive(::maxAge, maxAge)
        atMost(property = ::maxAge, value = maxAge, maximum = MAX_AGE)
    }

    override fun toString(): String =
        "ListeningSettings(isEnabled=$isEnabled, maxResources=$maxResources, maxAge=$maxAge)"

    /**
     * Holds the ceilings of the settings.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The longest [settle].
         *
         * @since 2.3.0
         */
        public val MAX_SETTLE: Duration = 1.minutes

        /**
         * The longest [maxAge].
         *
         * @since 2.3.0
         */
        public val MAX_AGE: Duration = 30.days
    }
}
