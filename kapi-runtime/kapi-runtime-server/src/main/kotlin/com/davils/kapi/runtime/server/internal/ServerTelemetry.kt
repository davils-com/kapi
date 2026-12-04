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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.telemetry.ServerEvent
import com.davils.kapi.runtime.server.telemetry.ServerTopics
import com.davils.kapi.runtime.server.telemetry.TelemetrySettings
import com.davils.kollect.core.Family
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.meter.Counter
import com.davils.kollect.core.meter.ExplicitBounds
import com.davils.kollect.core.meter.Timer
import com.davils.kollect.core.trace.Tracer
import com.davils.konfetti.core.publish.Emitter
import kotlin.time.Duration
import kotlin.time.TimeSource

private const val OPERATION: String = "operation"

private const val OUTCOME: String = "outcome"

private const val CHANNEL: String = "channel"

internal class ServerTelemetry(settings: TelemetrySettings) {
    val tracer: Tracer = settings.tracer

    val attributes: Map<String, String> = settings.attributes

    private val keys: List<String> = attributes.keys.toList()

    private val values: Array<String> = attributes.values.toTypedArray()

    val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic

    private val requests: Family<Counter>? = settings.meters?.let { registry -> requestsOf(registry, keys) }

    private val durations: Family<Timer>? = settings.meters?.let { registry ->
        durationsOf(registry, keys, settings.durationBounds)
    }

    private val sessions: Family<Counter>? = settings.meters?.let { registry -> sessionsOf(registry, keys) }

    private val events: Emitter<ServerEvent> = Emitter(settings.events, ServerTopics.EVENTS)

    fun served(operation: String, method: String, status: Int, duration: Duration) {
        requests?.run { labelled(operation, outcomeOf(status)).increment() }
        durations?.run { labelled(operation).record(duration) }
        emit { ServerEvent.Served(operation = operation, method = method, status = status, duration = duration) }
    }

    fun failed(operation: String, failure: Throwable) {
        emit { ServerEvent.Failed(operation, failure::class.simpleName ?: UNNAMED) }
    }

    fun opened(channel: String, protocol: String?) {
        sessions?.run { labelled(channel).increment() }
        emit { ServerEvent.ChannelOpened(channel, protocol) }
    }

    fun closed(channel: String, code: Int, duration: Duration) {
        emit { ServerEvent.ChannelClosed(channel = channel, code = code, duration = duration) }
    }

    private fun <M> Family<M>.labelled(vararg own: String): M = with(*own, *values)

    private fun emit(event: () -> ServerEvent) {
        events.emit(event)
    }

    private companion object {
        const val REQUESTS: String = "kapi.server.requests"
        const val DURATION: String = "kapi.server.request.duration"
        const val SESSIONS: String = "kapi.server.channel.sessions"
        const val UNNAMED: String = "Throwable"

        fun requestsOf(registry: MeterRegistry, keys: List<String>): Family<Counter> {
            val registration = registry.counter(REQUESTS) {
                description = "The requests of an operation by how they ended."
                labelKeys(OPERATION, OUTCOME, *keys.toTypedArray())
            }
            return registration.family
        }

        fun sessionsOf(registry: MeterRegistry, keys: List<String>): Family<Counter> {
            val registration = registry.counter(SESSIONS) {
                description = "The sessions of a WebSocket channel."
                labelKeys(CHANNEL, *keys.toTypedArray())
            }
            return registration.family
        }

        fun durationsOf(registry: MeterRegistry, keys: List<String>, fixed: ExplicitBounds?): Family<Timer> {
            val registration = registry.timer(DURATION) {
                description = "How long the requests of an operation took until their reply was handed to Ktor."
                labelKeys(OPERATION, *keys.toTypedArray())
                fixed?.let { found -> bounds = found }
            }
            return registration.family
        }

        fun outcomeOf(status: Int): String {
            if (status >= HttpStatus.INTERNAL_SERVER_ERROR) return "server_error"
            return "client_error".takeIf { status >= HttpStatus.BAD_REQUEST } ?: "success"
        }
    }
}
