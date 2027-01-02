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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kontinuity.retry.RetryConfig
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.atMost
import com.davils.kore.core.validation.nonNegative
import com.davils.kore.core.validation.positive

/**
 * How much a connection takes from a server and how often it tries. Immutable.
 *
 * @since 2.3.0
 */
public class ConnectionLimits internal constructor(builder: ConnectionLimitsBuilder) : Validatable {
    /**
     * The largest message of the server, in bytes.
     *
     * @since 2.3.0
     */
    public val maxMessageBytes: Int = builder.maxMessageBytes

    /**
     * The most pages of one list.
     *
     * @since 2.3.0
     */
    public val maxPages: Int = builder.maxPages

    /**
     * The most entries of one list. Everything past it is left out.
     *
     * @since 2.3.0
     */
    public val maxEntries: Int = builder.maxEntries

    /**
     * The longest list, in characters of all its pages and of what names them; each value counts for 16 more than its
     * text has.
     * Everything past it is left out.
     *
     * @since 2.3.0
     */
    public val maxListLength: Int = builder.maxListLength

    /**
     * The most resources whose contents are kept as long as the server allows; zero for none.
     *
     * @since 2.3.0
     */
    public val maxKeptResources: Int = builder.maxKeptResources

    /**
     * The most characters of kept contents, counted like those of a list. The contents kept for longest make room for
     * new ones, and contents larger than this are not kept.
     *
     * @since 2.3.0
     */
    public val maxKeptLength: Int = builder.maxKeptLength

    /**
     * The longest entry of [Connection.logs], counted like a list. A longer one is left out.
     *
     * @since 2.3.0
     */
    public val maxLogLength: Int = builder.maxLogLength

    /**
     * How often a question is asked again that has no effect on the server and whose answer did not arrive; zero for
     * never, and never more than [RetryConfig.HARD_ATTEMPTS] minus the first attempt.
     *
     * @since 2.3.0
     */
    public val maxRepeats: Int = builder.maxRepeats

    /**
     * How often a connection with a handshake takes up an answer again whose stream broke off; zero for never.
     *
     * @since 2.3.0
     */
    public val maxResumptions: Int = builder.maxResumptions

    override fun ValidationScope.validate() {
        positive(::maxMessageBytes, maxMessageBytes)
        positive(::maxPages, maxPages)
        positive(::maxEntries, maxEntries)
        atMost(::maxEntries, value = maxEntries, maximum = ContributionLimits.MAX_ENTRIES)
        positive(::maxListLength, maxListLength)
        nonNegative(::maxKeptResources, maxKeptResources)
        nonNegative(::maxKeptLength, maxKeptLength)
        nonNegative(::maxLogLength, maxLogLength)
        nonNegative(::maxRepeats, maxRepeats)
        atMost(::maxRepeats, value = maxRepeats, maximum = RetryConfig.HARD_ATTEMPTS - 1)
        nonNegative(::maxResumptions, maxResumptions)
    }

    override fun toString(): String = "ConnectionLimits(message=$maxMessageBytes, entries=$maxEntries)"
}
