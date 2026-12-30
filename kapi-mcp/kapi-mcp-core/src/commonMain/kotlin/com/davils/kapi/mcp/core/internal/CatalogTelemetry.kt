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

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.catalog.CatalogSettings
import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.core.telemetry.CatalogEvent
import com.davils.kapi.mcp.core.telemetry.CatalogTopics
import com.davils.kollect.core.Family
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.meter.Counter
import com.davils.kollect.core.meter.Timer
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.traced
import com.davils.konfetti.core.publish.Emitter

private const val SPAN: String = "kapi.mcp.call"

private const val KIND: String = "kind"

private const val NAME: String = "name"

private const val OUTCOME: String = "outcome"

internal class CatalogTelemetry(private val settings: CatalogSettings) {
    private val calls: Family<Counter>? = settings.meters?.let(::callsOf)

    private val durations: Family<Timer>? = settings.meters?.let(::durationsOf)

    private val events: Emitter<CatalogEvent> = Emitter(settings.events, CatalogTopics.EVENTS)

    suspend fun <R : Any> measured(
        kind: String,
        offer: Offer<*>,
        block: suspend () -> CallOutcome<R>,
    ): CallOutcome<R> {
        val started = settings.timeSource.markNow()
        val outcome = settings.tracer.traced(SPAN, SpanKind.Internal) { span ->
            span.attribute(key = "kapi.mcp.kind", value = kind)
            span.attribute(key = "kapi.mcp.name", value = offer.name)
            val ended = block()
            span.attribute(key = "kapi.mcp.outcome", value = labelOf(ended))
            ended
        }
        val label = labelOf(outcome)
        val duration = started.elapsedNow()
        calls?.run { with(kind, offer.name, label).increment() }
        durations?.run { with(kind, offer.name).record(duration) }
        if (outcome is CallOutcome.Failed) failed(offer, outcome.failureType)
        events.emit {
            CatalogEvent.Called(
                kind = kind,
                name = offer.name,
                namespace = offer.namespace,
                outcome = label,
                duration = duration,
            )
        }
        return outcome
    }

    fun added(namespace: String, isReplacement: Boolean) {
        events.emit { CatalogEvent.Added(namespace, isReplacement) }
    }

    fun removed(namespace: String) {
        events.emit { CatalogEvent.Removed(namespace) }
    }

    fun auditFailed(name: String, failure: Throwable) {
        events.emit { CatalogEvent.AuditFailed(name, typeOf(failure)) }
    }

    private fun failed(offer: Offer<*>, failureType: String) {
        events.emit {
            CatalogEvent.Failed(name = offer.name, namespace = offer.namespace, failureType = failureType)
        }
    }

    private companion object {
        fun callsOf(registry: MeterRegistry): Family<Counter> {
            val registration = registry.counter("kapi.mcp.calls") {
                description = "The calls of what a catalog offers by how they ended."
                labelKeys(KIND, NAME, OUTCOME)
            }
            return registration.family
        }

        fun durationsOf(registry: MeterRegistry): Family<Timer> {
            val registration = registry.timer("kapi.mcp.call.duration") {
                description = "How long the calls of what a catalog offers took, the wait for an approval included."
                labelKeys(KIND, NAME)
            }
            return registration.family
        }
    }
}
