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

package com.davils.kapi.runtime.client

import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.Spans
import com.davils.kapi.runtime.client.fixture.Tokens
import com.davils.kapi.runtime.client.fixture.collecting
import com.davils.kapi.runtime.client.fixture.ok
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.fixture.unauthorized
import com.davils.kapi.runtime.client.redirect.redirectPolicy
import com.davils.kapi.runtime.client.retry.CallProtection
import com.davils.kapi.runtime.client.stream.bytes
import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.meterRegistry
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.snapshot.HistogramPoint
import com.davils.kollect.core.snapshot.SumPoint
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.konfetti.core.eventBus
import com.davils.kontinuity.circuitbreaker.circuitBreaker
import com.davils.kontinuity.circuitbreaker.countBased
import com.davils.kontinuity.policy.Policy
import com.davils.kontinuity.policy.resilience
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.toList
import kotlinx.io.IOException

private const val API: String = "petstore"

private const val OPERATION: String = "listPets"

private const val CALLS: String = "kapi.client.calls"

private const val REPORTED: Int = 3

private const val SUCCESS: String = "success"

private val statuses: Map<HttpStatusCode, String> = mapOf(
    HttpStatusCode.OK to SUCCESS,
    HttpStatusCode.NotModified to SUCCESS,
    HttpStatusCode.NotFound to "client_error",
    HttpStatusCode.BadGateway to "server_error",
)

private const val HOST: String = "api.example.com"

private const val CALL_SPAN: String = "kapi.client.call"

private fun MockRequestHandleScope.answerOf(attempt: Int): HttpResponseData {
    if (attempt == 1) return respond(content = "", status = HttpStatusCode.BadGateway)
    return ok("[]")
}

private fun MeterRegistry.count(outcome: String): Double {
    val family = snapshot().family(MetricName.of(CALLS))
    val points = family?.points.orEmpty().filterIsInstance<SumPoint>()
    return points.single { point -> point.labels.values == listOf(API, OPERATION, outcome) }.value
}

private fun refusingAfter(calls: Int): Policy = resilience("pets-protection") {
    circuitBreaker(
        circuitBreaker("pets-breaker") {
            results = CallProtection.results
            slidingWindow = countBased(calls)
            minimumNumberOfCalls = calls
        },
    )
}

private suspend fun answersOf(isDefaultResilience: Boolean): Int {
    var answers = 0
    val exchanges = Exchanges(configure = { this.isDefaultResilience = isDefaultResilience }) {
        answers += 1
        answerOf(answers)
    }
    exchanges.execute(pets)
    return answers
}

class ApiClientTelemetryTest : FunSpec({
    context("the meters of a client") {
        statuses.forEach { [status, outcome] ->
            test("count a call answered with ${status.value} as $outcome") {
                val registry = meterRegistry()
                val exchanges = Exchanges(configure = {
                    name = API
                    meters = registry
                }) { respond(content = "", status = status) }

                exchanges.withClient { client ->
                    client.execute(pets)
                    client.execute(pets)
                }

                registry.count(outcome) shouldBe 2.0
            }
        }

        test("count a call that got no answer as failed and time every call of an operation") {
            val registry = meterRegistry()
            val exchanges = Exchanges(configure = {
                name = API
                meters = registry
            }) { throw IOException("refused") }

            exchanges.execute(pets)
            val timer = registry.snapshot().family(MetricName.of("kapi.client.call.duration"))

            registry.count("failed") shouldBe 1.0
            val points = timer?.points.orEmpty()
            points.filterIsInstance<HistogramPoint>().single().count shouldBe 1
        }
    }

    context("the default resilience") {
        test("retries a retryable call that met a server error and reports through the client") {
            answersOf(isDefaultResilience = true) shouldBe 2
        }

        test("is off when the builder turns it off") {
            answersOf(isDefaultResilience = false) shouldBe 1
        }
    }

    context("the trace of a client") {
        test("has one client span per call that names the operation, the status and how it ended") {
            val spans = Spans()
            val exchanges = Exchanges(configure = {
                name = API
                tracer = spans
            })

            exchanges.execute(pets)
            val span = spans.recorded.single { recorded -> recorded.operation == CALL_SPAN }

            span.operation shouldBe CALL_SPAN
            span.kind shouldBe SpanKind.Client
            span.attributes shouldBe mapOf(
                "kapi.api" to API,
                "kapi.operation" to OPERATION,
                "kapi.outcome" to SUCCESS,
                "http.response.status_code" to "200",
            )
            span.outcome shouldBe SpanOutcome.Ok
        }

        test("ends the span of a call that failed or met a server error as an error") {
            val spans = Spans()
            Exchanges(configure = { tracer = spans }) { throw IOException("refused") }.execute(pets)
            Exchanges(configure = { tracer = spans }) { respond(content = "", status = HttpStatusCode.BadGateway) }
                .execute(pets)

            val calls = spans.recorded.filter { span -> span.operation == CALL_SPAN }
            calls.map { span -> span.outcome } shouldBe listOf(SpanOutcome.Error, SpanOutcome.Error)
        }
    }

    context("the events of a client") {
        test("report redirects and refreshed credentials, naming no URL and no token") {
            coroutineScope {
                val bus = eventBus(this)
                bus.declare(ClientEvent.TOPIC)
                val secured = pets.change { security(listOf(SecurityUse("bearer", CredentialPlacement.Bearer))) }
                val exchanges = Exchanges(configure = {
                    events = bus
                    redirects = redirectPolicy()
                    credentials = credentials { scheme("bearer", Tokens(listOf("old", "new"))) }
                }) { request ->
                    val isMoved = request.url.encodedPath.endsWith("/moved")
                    val location = headersOf(name = HttpHeaders.Location, value = "/v1/moved")
                    val moved = respond(content = "", status = HttpStatusCode.Found, headers = location)
                    unauthorized().takeIf { isMoved } ?: moved
                }
                val reported = collecting(this, bus[ClientEvent.TOPIC], REPORTED)

                exchanges.withClient { client -> client.execute(secured) }

                reported.await().map(ClientEvent::toString) shouldBe listOf(
                    "Redirected(api, listPets, status=302, hop=1, isCrossOrigin=false)",
                    "Refreshed(api, listPets, bearer, isRefreshed=true)",
                    "Redirected(api, listPets, status=302, hop=1, isCrossOrigin=false)",
                )
                bus.close()
            }
        }

        test("report a call the protection refused and a stream that broke off, naming no URL and no message") {
            coroutineScope {
                val bus = eventBus(this)
                bus.declare(ClientEvent.TOPIC)
                val exchanges = Exchanges(configure = {
                    events = bus
                    isDefaultResilience = false
                    protection = refusingAfter(1)
                }) { throw IOException("$HOST is down") }
                val reported = collecting(this, bus[ClientEvent.TOPIC], 2)

                exchanges.withClient { client ->
                    client.bytes(pets).toList()
                    client.execute(pets)
                }

                val told = reported.await().map(ClientEvent::toString)
                told shouldBe listOf(
                    "StreamEnded(api, listPets, Unreachable)",
                    "Rejected(api, listPets, circuit-breaker)",
                )
                bus.close()
            }
        }
    }
})
