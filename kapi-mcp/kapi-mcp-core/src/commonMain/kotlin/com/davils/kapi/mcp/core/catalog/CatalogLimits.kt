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

package com.davils.kapi.mcp.core.catalog

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.violation.ViolationCode
import kotlin.reflect.KProperty
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

/**
 * How much a catalog holds and how much it does at once. Immutable.
 *
 * @since 2.3.0
 */
public class CatalogLimits internal constructor(builder: CatalogLimitsBuilder) : Validatable {
    /**
     * The most contributions.
     *
     * @since 2.3.0
     */
    public val maxContributions: Int = builder.maxContributions

    /**
     * The most tools of all contributions together.
     *
     * @since 2.3.0
     */
    public val maxTools: Int = builder.maxTools

    /**
     * The most resources of all contributions together.
     *
     * @since 2.3.0
     */
    public val maxResources: Int = builder.maxResources

    /**
     * The most templates of all contributions together.
     *
     * @since 2.3.0
     */
    public val maxTemplates: Int = builder.maxTemplates

    /**
     * The most prompts of all contributions together.
     *
     * @since 2.3.0
     */
    public val maxPrompts: Int = builder.maxPrompts

    /**
     * The longest name of a tool or a prompt in the catalog.
     *
     * @since 2.3.0
     */
    public val maxNameLength: Int = builder.maxNameLength

    /**
     * The most handlers that run at once. A call past it is refused at once and never waits.
     *
     * @since 2.3.0
     */
    public val maxConcurrentCalls: Int = builder.maxConcurrentCalls

    /**
     * The most handlers that run at once for one principal, so that nobody takes the places of the others. A handler
     * that calls the catalog itself counts twice. Callers nobody authenticated only share [maxConcurrentCalls].
     *
     * @since 2.3.0
     */
    public val maxConcurrentCallsPerPrincipal: Int = builder.maxConcurrentCallsPerPrincipal

    /**
     * The most calls that wait for an approval at once.
     *
     * @since 2.3.0
     */
    public val maxPendingApprovals: Int = builder.maxPendingApprovals

    /**
     * The most calls of one principal that wait for an approval at once. Callers nobody authenticated only share
     * [maxPendingApprovals].
     *
     * @since 2.3.0
     */
    public val maxPendingApprovalsPerPrincipal: Int = builder.maxPendingApprovalsPerPrincipal

    /**
     * How long a handler may run.
     *
     * @since 2.3.0
     */
    public val callTimeout: Duration = builder.callTimeout

    /**
     * How long a call waits for its approval.
     *
     * @since 2.3.0
     */
    public val approvalTimeout: Duration = builder.approvalTimeout

    override fun ValidationScope.validate() {
        val entries = listOf(
            ::maxContributions to maxContributions,
            ::maxTools to maxTools,
            ::maxResources to maxResources,
            ::maxTemplates to maxTemplates,
            ::maxPrompts to maxPrompts,
        )
        entries.forEach { [property, value] ->
            within(property = property, value = value, ceiling = ContributionLimits.MAX_ENTRIES)
        }
        within(property = ::maxNameLength, value = maxNameLength, ceiling = ContributionLimits.MAX_NAME_LENGTH)
        val calls = listOf(
            ::maxConcurrentCalls to maxConcurrentCalls,
            ::maxConcurrentCallsPerPrincipal to maxConcurrentCallsPerPrincipal,
            ::maxPendingApprovals to maxPendingApprovals,
            ::maxPendingApprovalsPerPrincipal to maxPendingApprovalsPerPrincipal,
        )
        calls.forEach { [property, value] -> within(property = property, value = value, ceiling = MAX_CALLS) }
        within(::callTimeout, callTimeout)
        within(::approvalTimeout, approvalTimeout)
    }

    /**
     * Shows the limits of the calls.
     *
     * @return the limits as text.
     * @since 2.3.0
     */
    override fun toString(): String = "CatalogLimits(maxTools=$maxTools, maxConcurrentCalls=$maxConcurrentCalls, " +
        "maxConcurrentCallsPerPrincipal=$maxConcurrentCallsPerPrincipal, " +
        "callTimeout=$callTimeout, approvalTimeout=$approvalTimeout)"

    /**
     * Holds the ceilings of the limits.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The most calls that may run or wait for an approval at once, whatever is configured.
         *
         * @since 2.3.0
         */
        public const val MAX_CALLS: Int = 100_000

        /**
         * The longest a handler may run or an approval may take, whatever is configured.
         *
         * @since 2.3.0
         */
        public val MAX_TIMEOUT: Duration = 24.hours

        private val MIN_TIMEOUT: Duration = 1.milliseconds

        private fun ValidationScope.within(property: KProperty<*>, value: Int, ceiling: Int) {
            if (value !in 1..ceiling) fail(property, "must lie between 1 and $ceiling", ViolationCode.OUT_OF_RANGE)
        }

        private fun ValidationScope.within(property: KProperty<*>, value: Duration) {
            if (value !in MIN_TIMEOUT..MAX_TIMEOUT) {
                fail(property, "must lie between $MIN_TIMEOUT and $MAX_TIMEOUT", ViolationCode.OUT_OF_RANGE)
            }
        }
    }
}
