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

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private const val DEFAULT_CONTRIBUTIONS: Int = 256

private const val DEFAULT_ENTRIES: Int = 1_024

private const val DEFAULT_NAME_LENGTH: Int = 64

private const val DEFAULT_CALLS: Int = 64

private const val DEFAULT_CALLS_PER_PRINCIPAL: Int = 16

private const val DEFAULT_APPROVALS: Int = 256

private const val DEFAULT_APPROVALS_PER_PRINCIPAL: Int = 32

/**
 * Declares [CatalogLimits]. Not thread-safe; the limits it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class CatalogLimitsBuilder internal constructor() : ValidatingBuilder<CatalogLimits>() {
    override val subject: String get() = "catalog limits"

    /**
     * See [CatalogLimits.maxContributions]; 256 by default.
     *
     * @since 2.3.0
     */
    public var maxContributions: Int = DEFAULT_CONTRIBUTIONS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.maxTools]; 1,024 by default.
     *
     * @since 2.3.0
     */
    public var maxTools: Int = DEFAULT_ENTRIES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.maxResources]; 1,024 by default.
     *
     * @since 2.3.0
     */
    public var maxResources: Int = DEFAULT_ENTRIES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.maxTemplates]; 1,024 by default.
     *
     * @since 2.3.0
     */
    public var maxTemplates: Int = DEFAULT_ENTRIES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.maxPrompts]; 1,024 by default.
     *
     * @since 2.3.0
     */
    public var maxPrompts: Int = DEFAULT_ENTRIES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.maxNameLength]; 64 by default, because common clients take no longer names although the
     * protocol allows 128 characters.
     *
     * @since 2.3.0
     */
    public var maxNameLength: Int = DEFAULT_NAME_LENGTH
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.maxConcurrentCalls]; 64 by default.
     *
     * @since 2.3.0
     */
    public var maxConcurrentCalls: Int = DEFAULT_CALLS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.maxConcurrentCallsPerPrincipal]; 16 by default.
     *
     * @since 2.3.0
     */
    public var maxConcurrentCallsPerPrincipal: Int = DEFAULT_CALLS_PER_PRINCIPAL
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.maxPendingApprovals]; 256 by default.
     *
     * @since 2.3.0
     */
    public var maxPendingApprovals: Int = DEFAULT_APPROVALS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.maxPendingApprovalsPerPrincipal]; 32 by default.
     *
     * @since 2.3.0
     */
    public var maxPendingApprovalsPerPrincipal: Int = DEFAULT_APPROVALS_PER_PRINCIPAL
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.callTimeout]; one minute by default.
     *
     * @since 2.3.0
     */
    public var callTimeout: Duration = 1.minutes
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogLimits.approvalTimeout]; two minutes by default.
     *
     * @since 2.3.0
     */
    public var approvalTimeout: Duration = 2.minutes
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): CatalogLimits = CatalogLimits(this)
}
