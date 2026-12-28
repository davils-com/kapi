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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.ClientEvent
import com.davils.kapi.runtime.client.ClientSettings
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.core.log.LogWriter
import com.davils.kapi.runtime.core.log.Occurrences
import com.davils.kollect.core.Family
import com.davils.kollect.core.meter.Counter
import com.davils.kollect.core.meter.Timer
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.LogLevel

private const val SPAN: String = "kapi.client.call"

private const val CALLS: String = "kapi.client.calls"

private const val DURATION: String = "kapi.client.call.duration"

private const val API: String = "api"

private const val OPERATION: String = "operation"

private const val OUTCOME: String = "outcome"

private const val API_ATTRIBUTE: String = "kapi.api"

private const val OPERATION_ATTRIBUTE: String = "kapi.operation"

private const val OUTCOME_ATTRIBUTE: String = "kapi.outcome"

private const val STATUS_ATTRIBUTE: String = "http.response.status_code"

private const val ATTEMPT_FIELD: String = "kapi.attempt"

private const val REASON_FIELD: String = "kapi.reason"

private const val FAILURE_FIELD: String = "kapi.failure"

private const val UNNAMED: String = "unknown"

private const val LOGGER: String = "client"

internal class ClientTelemetry(private val settings: ClientSettings) {
    private val calls: Family<Counter>? = settings.meters?.run {
        val declared = counter(CALLS) {
            description = "The calls of an operation by their outcome."
            labelKeys(API, OPERATION, OUTCOME)
        }
        declared.family
    }

    private val durations: Family<Timer>? = settings.meters?.run {
        val declared = timer(DURATION) {
            description = "How long a call took, its retries and redirects included."
            labelKeys(API, OPERATION)
        }
        declared.family
    }

    private val events: Emitter<ClientEvent> = Emitter(settings.events, ClientEvent.TOPIC)

    private val log: LogWriter = LogWriter(settings.logger, LOGGER)

    private val retries: Occurrences = Occurrences()

    private val rejections: Occurrences = Occurrences()

    private val aborts: Occurrences = Occurrences()

    suspend fun calling(call: Call, block: suspend () -> Exchange): Exchange {
        val started = settings.timeSource.markNow()
        val span = settings.tracer.start(SPAN, SpanKind.Client)
        var outcome = SpanOutcome.Error
        try {
            span.attribute(key = API_ATTRIBUTE, value = settings.name)
            span.attribute(key = OPERATION_ATTRIBUTE, value = call.operation)
            val exchange = block()
            val tag = CallOutcome.of(exchange)
            span.attribute(key = OUTCOME_ATTRIBUTE, value = tag.tag)
            val answered = exchange as? Exchange.Answered
            answered?.let { found -> span.attribute(key = STATUS_ATTRIBUTE, value = "${found.status}") }
            outcome = SpanOutcome.Ok.takeIf { tag == CallOutcome.Success || tag == CallOutcome.ClientError } ?: outcome
            calls?.run { with(settings.name, call.operation, tag.tag).increment() }
            durations?.run { with(settings.name, call.operation).record(started.elapsedNow()) }
            return exchange
        } finally {
            span.end(outcome)
        }
    }

    fun emit(event: () -> ClientEvent) {
        events.emit(event)
    }

    fun retried(call: Call, attempt: Int) {
        log.repeated(retries, LogLevel.Warn) {
            field(name = API_ATTRIBUTE, value = settings.name)
            field(name = OPERATION_ATTRIBUTE, value = call.operation)
            field(name = ATTEMPT_FIELD, value = attempt)
            "A call is sent again after an attempt that failed."
        }
    }

    fun rejected(call: Call, reason: String) {
        emit { ClientEvent.Rejected(api = settings.name, operation = call.operation, reason = reason) }
        log.repeated(rejections, LogLevel.Warn) {
            field(name = API_ATTRIBUTE, value = settings.name)
            field(name = OPERATION_ATTRIBUTE, value = call.operation)
            field(name = REASON_FIELD, value = reason)
            "The protection of the client refused a call."
        }
    }

    fun streamEnded(call: Call, exchange: Exchange) {
        val failed = exchange as? Exchange.Failed ?: return
        val failure = failed.failure::class.simpleName ?: UNNAMED
        emit { ClientEvent.StreamEnded(api = settings.name, operation = call.operation, failure = failure) }
        log.repeated(aborts, LogLevel.Warn) {
            field(name = API_ATTRIBUTE, value = settings.name)
            field(name = OPERATION_ATTRIBUTE, value = call.operation)
            field(name = FAILURE_FIELD, value = failure)
            "A stream ended before its last event."
        }
    }
}
