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

import com.davils.kapi.runtime.server.ServerViolationCodes
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.meter.ExplicitBounds
import com.davils.kollect.core.name.LabelKey
import com.davils.kollect.core.trace.Tracer
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * Where a server reports: the spans of its tracer, the meters of a registry and the events of an event bus.
 *
 * Every request of an operation runs in a span `kapi.server.request` of kind server with the attributes
 * `kapi.operation`, `http.request.method` and `http.response.status_code`. The registry, when given, counts the
 * requests in `kapi.server.requests` by operation and outcome (`success`, `client_error`, `server_error`), times them
 * in `kapi.server.request.duration` by operation and counts the sessions of channels in `kapi.server.channel.sessions`
 * by channel. The constant [attributes], such as an `exposure` of `mesh`, are added to the span and to every series
 * of these meters, so that the requests of one listener or one installation can be told apart; [durationBounds]
 * fixes the buckets of `kapi.server.request.duration` in seconds, so that series of every instance aggregate. The
 * event bus, when given, carries every [ServerEvent] on [ServerTopics.EVENTS]; an event is built only
 * when the topic has a consumer, and one the bus refuses is dropped, never waited for. kapi logs nothing. The settings
 * are immutable and safe to share between threads.
 *
 * @since 1.0.0
 */
public class TelemetrySettings internal constructor(builder: TelemetrySettingsBuilder) : Validatable {
    /**
     * The tracer of the spans; [Tracer.None] by default.
     *
     * @since 1.0.0
     */
    public val tracer: Tracer = builder.tracer

    /**
     * The registry of the meters, or `null` for none.
     *
     * @since 1.0.0
     */
    public val meters: MeterRegistry? = builder.registry

    /**
     * The event bus of the events, or `null` for none.
     *
     * @since 1.0.0
     */
    public val events: EventBus? = builder.bus

    /**
     * The constant attributes of every span and meter of the server, by label key in the order they were set, at
     * most [MAX_ATTRIBUTES]; empty by default.
     *
     * @since 1.3.0
     */
    public val attributes: Map<String, String> = builder.constants.toMap()

    /**
     * The upper bounds in seconds of the buckets of `kapi.server.request.duration`, at most [MAX_DURATION_BOUNDS], or
     * `null` for the defaults of the registry.
     *
     * @since 1.3.0
     */
    public val durationBounds: ExplicitBounds? = builder.bounds

    private val declared: List<Pair<String, String>> = builder.constants.toList()

    override fun ValidationScope.validate() {
        if (declared.size > MAX_ATTRIBUTES) {
            fail(::attributes, "must hold at most $MAX_ATTRIBUTES", ServerViolationCodes.TELEMETRY_ATTRIBUTE_INVALID)
        }
        val names = declared.map { (name, _) -> name }
        val isNamed = names.all(::isKey) && names.distinct().size == names.size
        if (!isNamed) {
            fail(::attributes, "must have distinct label keys", ServerViolationCodes.TELEMETRY_ATTRIBUTE_INVALID)
        }
        if (!declared.all { (_, value) -> isValue(value) }) {
            fail(::attributes, "must have printable values", ServerViolationCodes.TELEMETRY_ATTRIBUTE_INVALID)
        }
        val count = durationBounds?.run { values.size } ?: 1
        if (count !in 1..MAX_DURATION_BOUNDS) {
            fail(::durationBounds, "must hold 1 to $MAX_DURATION_BOUNDS", ServerViolationCodes.DURATION_BOUNDS_INVALID)
        }
    }

    override fun toString(): String = "TelemetrySettings(meters=${meters != null}, events=${events != null}, " +
        "attributes=${attributes.size})"

    /**
     * The default settings.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * The settings that trace, count and publish nothing.
         *
         * @since 1.0.0
         */
        public val None: TelemetrySettings = TelemetrySettingsBuilder().build()

        /**
         * The most constant attributes: 4.
         *
         * @since 1.3.0
         */
        public const val MAX_ATTRIBUTES: Int = 4

        /**
         * The longest value of a constant attribute: 64 characters.
         *
         * @since 1.3.0
         */
        public const val MAX_ATTRIBUTE_LENGTH: Int = 64

        /**
         * The most bounds of the request durations: 24.
         *
         * @since 1.3.0
         */
        public const val MAX_DURATION_BOUNDS: Int = 24

        private val reserved: Set<String> = setOf("operation", "outcome", "channel")

        private fun isKey(name: String): Boolean {
            val key = LabelKey.ofOrNull(name)
            return key != null && !key.isReserved && name !in reserved
        }

        private fun isValue(value: String): Boolean =
            value.length in 1..MAX_ATTRIBUTE_LENGTH && value.all { char -> char in ' '..'~' } && value.isNotBlank()
    }
}
