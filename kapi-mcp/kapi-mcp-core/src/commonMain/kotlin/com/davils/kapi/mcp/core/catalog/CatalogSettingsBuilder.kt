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
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.TimeSource

/**
 * Declares [CatalogSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class CatalogSettingsBuilder internal constructor() : ValidatingBuilder<CatalogSettings>() {
    override val subject: String get() = "catalog settings"

    internal val interceptors: MutableList<CallInterceptor> = mutableListOf()

    internal var limits: CatalogLimits = CatalogLimitsBuilder().build()
        private set

    internal var registry: MeterRegistry? = null
        private set

    internal var bus: EventBus? = null
        private set

    /**
     * See [CatalogSettings.naming]; [CatalogNaming.PREFIXED] by default.
     *
     * @since 2.3.0
     */
    public var naming: CatalogNaming = CatalogNaming.PREFIXED
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogSettings.visibility]; [Visibility.ALL] by default.
     *
     * @since 2.3.0
     */
    public var visibility: Visibility = Visibility.ALL
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogSettings.approvalPolicy]; [ApprovalPolicy.READ_ONLY_DIRECT] by default.
     *
     * @since 2.3.0
     */
    public var approvalPolicy: ApprovalPolicy = ApprovalPolicy.READ_ONLY_DIRECT
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogSettings.approvalGate]; `null` by default, which refuses every call that needs an approval.
     *
     * @since 2.3.0
     */
    public var approvalGate: ApprovalGate? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogSettings.interceptorReach]; [InterceptorReach.Own] by default.
     *
     * @since 2.3.0
     */
    public var interceptorReach: InterceptorReach = InterceptorReach.Own
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogSettings.audit]; `null` by default.
     *
     * @since 2.3.0
     */
    public var audit: CallAudit? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogSettings.tracer]; [Tracer.None] by default.
     *
     * @since 2.3.0
     */
    public var tracer: Tracer = Tracer.None
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [CatalogSettings.timeSource]; [TimeSource.Monotonic] by default.
     *
     * @since 2.3.0
     */
    public var timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Declares how much the catalog holds and does at once.
     *
     * @param block the limits.
     * @since 2.3.0
     */
    public fun limits(block: CatalogLimitsBuilder.() -> Unit) {
        val declared = nested(builder = CatalogLimitsBuilder(), property = CatalogSettings::limits, block = block)
        declared?.let { found -> limits = found }
    }

    /**
     * Adds an interceptor of the application, which sees every call. Several run in the order they were added.
     *
     * @param interceptor the interceptor.
     * @since 2.3.0
     */
    public fun intercept(interceptor: CallInterceptor) {
        checkOpen()
        interceptors += interceptor
    }

    /**
     * Records the meters `kapi.mcp.calls` and `kapi.mcp.call.duration` in [registry].
     *
     * @param registry the registry.
     * @since 2.3.0
     */
    public fun meters(registry: MeterRegistry) {
        checkOpen()
        this.registry = registry
    }

    /**
     * Publishes every [com.davils.kapi.mcp.core.telemetry.CatalogEvent] on [bus].
     *
     * @param bus the event bus.
     * @since 2.3.0
     */
    public fun events(bus: EventBus) {
        checkOpen()
        this.bus = bus
    }

    override fun assemble(): CatalogSettings = CatalogSettings(this)
}
