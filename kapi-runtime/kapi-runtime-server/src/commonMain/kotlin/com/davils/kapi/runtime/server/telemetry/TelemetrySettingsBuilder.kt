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

package com.davils.kapi.runtime.server.telemetry

import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.meter.ExplicitBounds
import com.davils.kollect.core.trace.Tracer
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Configures [TelemetrySettings].
 *
 * A builder is not thread-safe; the settings it builds are.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class TelemetrySettingsBuilder internal constructor() : ValidatingBuilder<TelemetrySettings>() {
    override val subject: String get() = "telemetry settings"

    /**
     * See [TelemetrySettings.tracer].
     *
     * @since 1.0.0
     */
    public var tracer: Tracer = Tracer.None
        set(value) {
            checkOpen()
            field = value
        }

    internal var registry: MeterRegistry? = null
        private set

    internal var bus: EventBus? = null
        private set

    internal val constants: MutableList<Pair<String, String>> = mutableListOf()

    internal var bounds: ExplicitBounds? = null
        private set

    /**
     * Records the meters of the server in [registry]; see [TelemetrySettings.meters].
     *
     * @param registry the registry.
     * @since 1.0.0
     */
    public fun meters(registry: MeterRegistry) {
        checkOpen()
        this.registry = registry
    }

    /**
     * Publishes the events of the server on [bus]; see [TelemetrySettings.events].
     *
     * @param bus the event bus.
     * @since 1.0.0
     */
    public fun events(bus: EventBus) {
        checkOpen()
        this.bus = bus
    }

    /**
     * Adds the constant attribute [name] with [value] to every span and every series of the meters of the server,
     * such as `attribute("exposure", "mesh")`; see [TelemetrySettings.attributes].
     *
     * The attributes are part of the identity of every series, so they hold only values an installation knows when it
     * starts, never anything from a request.
     *
     * @param name the label key, such as `exposure`; not a key of kollect or of the server: `operation`, `outcome` and
     * `channel`.
     * @param value the value, 1 to [TelemetrySettings.MAX_ATTRIBUTE_LENGTH] characters of printable ASCII.
     * @throws com.davils.kore.core.validation.report.ValidationException when the settings are built, if [name] is no
     * valid or a repeated label key, [value] is invalid, or more than [TelemetrySettings.MAX_ATTRIBUTES] attributes
     * are set.
     * @since 1.3.0
     */
    public fun attribute(name: String, value: String) {
        checkOpen()
        constants += name to value
    }

    /**
     * Fixes the bounds in seconds of the buckets of `kapi.server.request.duration`, such as
     * `durationBounds(ExplicitBounds.of(0.005, 0.01, 0.05, 0.1, 0.5, 1.0))`; see [TelemetrySettings.durationBounds].
     *
     * @param bounds the bounds, 1 to [TelemetrySettings.MAX_DURATION_BOUNDS] of them.
     * @throws com.davils.kore.core.validation.report.ValidationException when the settings are built, if there are
     * more than [TelemetrySettings.MAX_DURATION_BOUNDS] bounds or none.
     * @since 1.3.0
     */
    public fun durationBounds(bounds: ExplicitBounds) {
        checkOpen()
        this.bounds = bounds
    }

    override fun assemble(): TelemetrySettings = TelemetrySettings(this)
}
