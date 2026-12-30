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

import com.davils.kapi.mcp.core.approval.ApprovalGate
import com.davils.kapi.mcp.core.approval.ApprovalPolicy
import com.davils.kapi.mcp.core.audit.CallAudit
import com.davils.kapi.mcp.core.call.CallInterceptor
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.trace.Tracer
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import kotlin.time.TimeSource

/**
 * How a [Catalog] names, shows, approves, bounds and reports what it offers. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class CatalogSettings internal constructor(builder: CatalogSettingsBuilder) : Validatable {
    /**
     * How tools and prompts are named.
     *
     * @since 2.3.0
     */
    public val naming: CatalogNaming = builder.naming

    /**
     * What a caller sees.
     *
     * @since 2.3.0
     */
    public val visibility: Visibility = builder.visibility

    /**
     * Which calls need an approval.
     *
     * @since 2.3.0
     */
    public val approvalPolicy: ApprovalPolicy = builder.approvalPolicy

    /**
     * Who approves, or `null` if nobody does; calls that need an approval are refused then.
     *
     * @since 2.3.0
     */
    public val approvalGate: ApprovalGate? = builder.approvalGate

    /**
     * The interceptors of the application, in the order they run.
     *
     * @since 2.3.0
     */
    public val interceptors: List<CallInterceptor> = builder.interceptors.immutableList()

    /**
     * Which calls the interceptors of a contribution see.
     *
     * @since 2.3.0
     */
    public val interceptorReach: InterceptorReach = builder.interceptorReach

    /**
     * What records the calls of tools, or `null`.
     *
     * @since 2.3.0
     */
    public val audit: CallAudit? = builder.audit

    /**
     * How much the catalog holds and does at once.
     *
     * @since 2.3.0
     */
    public val limits: CatalogLimits = builder.limits

    /**
     * What records a span per call.
     *
     * @since 2.3.0
     */
    public val tracer: Tracer = builder.tracer

    /**
     * Where the meters go, or `null`.
     *
     * @since 2.3.0
     */
    public val meters: MeterRegistry? = builder.registry

    /**
     * Where the events go, or `null`.
     *
     * @since 2.3.0
     */
    public val events: EventBus? = builder.bus

    /**
     * What measures durations and the age of approvals.
     *
     * @since 2.3.0
     */
    public val timeSource: TimeSource.WithComparableMarks = builder.timeSource

    override fun ValidationScope.validate(): Unit = Unit

    /**
     * Shows what is set.
     *
     * @return the settings as text.
     * @since 2.3.0
     */
    override fun toString(): String = "CatalogSettings($naming, hasApprovalGate=${approvalGate != null}, " +
        "interceptorReach=$interceptorReach, isAudited=${audit != null}, $limits)"
}
