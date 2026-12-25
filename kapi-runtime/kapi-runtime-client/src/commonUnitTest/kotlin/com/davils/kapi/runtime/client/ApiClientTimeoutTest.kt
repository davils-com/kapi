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

import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.call.Timeout
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.SignIn
import com.davils.kapi.runtime.client.fixture.ok
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.fixture.unauthorized
import com.davils.kapi.runtime.client.pipeline.CallPhase
import com.davils.kapi.runtime.client.retry.CallRetry
import com.davils.kapi.runtime.client.stream.StreamEvent
import com.davils.kapi.runtime.client.stream.bytes
import com.davils.kapi.runtime.client.stream.events
import com.davils.kapi.runtime.client.stream.lines
import com.davils.kapi.runtime.client.stream.reconnection
import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.encoded
import com.davils.kontinuity.core.backoff.fixed
import com.davils.kontinuity.policy.resilience
import com.davils.kontinuity.retry.retry
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

private const val CONNECT: Long = 2_000

private const val SOCKET: Long = 3_000

private const val BEARER: String = "bearer"

private const val ATTEMPTS: Int = 3

private const val LINES: Int = 5

private const val STEPS: Int = 4

private const val SILENT_EVENTS: Int = 3

private const val PLAIN: String = "identity"

private const val MOST: Double = 0.6

private val LIMIT: Duration = 1.seconds

private val SOON: Duration = 5.seconds

private val WHOLE: Duration = 4.seconds

private val PAUSE: Duration = 6.seconds

private val brief: Call = pets.change { timeout(request = LIMIT) }

private val quiet: Call = pets.change { timeout(socket = 50.milliseconds) }

private val secured: Call = brief.change { security(listOf(SecurityUse(BEARER, CredentialPlacement.Bearer))) }

private fun MockRequestHandleScope.overloaded(): HttpResponseData {
    val headers = headersOf(name = HttpHeaders.RetryAfter, value = "6")
    return respond(content = "", status = HttpStatusCode.ServiceUnavailable, headers = headers)
}

private fun silent(coding: ContentCoding?): Exchanges = Exchanges(configure = {
    isDefaultResilience = false
    contentCodings = ContentCoding.entries
}) {
    val event = "data: 1\n\n".encodeToByteString()
    val body = ByteChannel()
    body.writeFully((coding?.encoded(event) ?: event).toByteArray())
    body.flush()
    val headers = Headers.build {
        append(name = HttpHeaders.ContentType, value = "text/event-stream")
        coding?.let { found -> append(name = HttpHeaders.ContentEncoding, value = found.token) }
    }
    respond(content = body, headers = headers)
}

private fun steady(dispatcher: CoroutineDispatcher = Dispatchers.Default): ByteReadChannel {
    val body = CoroutineScope(dispatcher).writer {
        repeat(LINES) { number ->
            delay(PAUSE / STEPS)
            channel.writeFully("$number\n".encodeToByteArray())
            channel.flush()
        }
    }
    return body.channel
}

private val timedOut: Exchange = Exchange.Failed(CallFailure.TimedOut)

class ApiClientTimeoutTest : FunSpec({
    context("a call the server does not answer in time") {
        test("is a timeout after the time the call allows") {
            val exchanges = Exchanges {
                delay(1.minutes)
                ok("[]")
            }

            exchanges.execute(pets.change { timeout(request = 20.milliseconds) }) shouldBe timedOut
        }

        test("is a timeout after the time the client allows when the call names none") {
            val exchanges = Exchanges(configure = { timeout = Timeout(request = 20.milliseconds) }) {
                delay(1.minutes)
                ok("[]")
            }

            exchanges.execute(pets) shouldBe timedOut
        }

        test("is answered when the call allows more time than the client") {
            val exchanges = Exchanges(configure = { timeout = Timeout(request = 20.milliseconds) }) {
                delay(100.milliseconds)
                ok("[]")
            }

            exchanges.execute(pets.change { timeout(request = 1.minutes) }).shouldBeInstanceOf<Exchange.Answered>()
        }
    }

    context("the time a connection and a read may take") {
        test("is handed to the engine from the call before the client") {
            val exchanges = Exchanges(configure = { timeout = Timeout(connect = 9.seconds, socket = 3.seconds) })

            exchanges.execute(pets.change { timeout(connect = 2.seconds) })
            val limits = exchanges.requests.single().getCapabilityOrNull(HttpTimeoutCapability)

            limits?.connectTimeoutMillis shouldBe CONNECT
            limits?.socketTimeoutMillis shouldBe SOCKET
            limits?.requestTimeoutMillis shouldBe null
        }

        test("is rounded up to a whole millisecond for the engine, and may have no end") {
            val exchanges = Exchanges()
            val tiny = pets.change { timeout(connect = 500.microseconds, socket = 1_500.microseconds) }
            val endless = pets.change { timeout(connect = Duration.INFINITE, socket = Duration.INFINITE) }

            exchanges.execute(tiny)
            exchanges.execute(endless)
            val limits = exchanges.requests.map { request -> request.getCapabilityOrNull(HttpTimeoutCapability) }

            limits.map { limit -> limit?.connectTimeoutMillis }.distinct() shouldBe listOf(1, Long.MAX_VALUE)
            limits.map { limit -> limit?.socketTimeoutMillis }.distinct() shouldBe listOf(2, Long.MAX_VALUE)
        }

        test("is left to the engine when nothing names one") {
            val exchanges = Exchanges()

            exchanges.execute(pets)

            exchanges.requests.single().getCapabilityOrNull(HttpTimeoutCapability) shouldBe null
        }

        test("is not cut by the request timeout of the engine when kapi measures it or the call is a stream") {
            val exchanges = Exchanges()

            exchanges.execute(pets.change { timeout(request = 1.minutes) })
            exchanges.withClient { client -> client.bytes(pets).toList() }

            exchanges.requests.map { request ->
                request.getCapabilityOrNull(HttpTimeoutCapability)?.requestTimeoutMillis
            } shouldBe List(2) { HttpTimeoutConfig.INFINITE_TIMEOUT_MS }
        }
    }

    context("the time of the whole call") {
        test("ends it with the last answer when the pause before the next attempt does not fit") {
            val exchanges = Exchanges { overloaded() }
            val call = pets.change { timeout(request = SOON) }

            val [exchange, taken] = measureTimedValue { exchanges.execute(call) }

            exchange.shouldBeInstanceOf<Exchange.Answered>().status shouldBe HttpStatusCode.ServiceUnavailable.value
            taken shouldBeLessThan SOON
            exchanges.requests.size shouldBe 1
        }

        test("covers every attempt at a server that does not answer") {
            val exchanges = Exchanges { awaitCancellation() }

            val [exchange, taken] = measureTimedValue { exchanges.execute(brief) }

            exchange shouldBe timedOut
            taken shouldBeLessThan SOON
            exchanges.requests.size shouldBe 1
        }

        test("covers the second attempt after a 401") {
            val source = SignIn("stale") { "fresh" }
            val exchanges = Exchanges(configure = { credentials = credentials { scheme(BEARER, source) } }) {
                delay(WHOLE * MOST)
                unauthorized()
            }
            val call = secured.change { timeout(request = WHOLE) }

            val [exchange, taken] = measureTimedValue { exchanges.execute(call) }

            exchange shouldBe timedOut
            taken shouldBeLessThan WHOLE * 2
            exchanges.requests.size shouldBe 2
        }

        test("covers a source of credentials that hangs") {
            val source = SignIn(null) { awaitCancellation() }
            val exchanges = Exchanges(configure = { credentials = credentials { scheme(BEARER, source) } })

            val [exchange, taken] = measureTimedValue { exchanges.execute(secured) }

            exchange shouldBe timedOut
            taken shouldBeLessThan SOON
            exchanges.requests.shouldBeEmpty()
        }

        test("covers the pauses of a policy of the application that knows no deadline") {
            val waiting = retry("waiting") {
                backoff = fixed(1.minutes)
                results = CallRetry.results
            }
            val exchanges = Exchanges(configure = { resilience = resilience("own") { retry(waiting) } }) {
                overloaded()
            }

            val [exchange, taken] = measureTimedValue { exchanges.execute(brief) }

            exchange shouldBe timedOut
            taken shouldBeLessThan SOON
        }

        test("is cut by an interceptor that allows less, and by nothing when it allows more") {
            val limits = listOf(null, 1.minutes).map { whole -> whole to LIMIT } + (LIMIT to 1.minutes)
            limits.forEach { [whole, own] ->
                val exchanges = Exchanges(configure = {
                    isDefaultResilience = false
                    intercept(CallPhase.Prepare, "limit") { trip ->
                        trip.withCall(trip.call.change { timeout(request = own) })
                    }
                }) { awaitCancellation() }

                val call = whole?.let { limit -> pets.change { timeout(request = limit) } } ?: pets
                val [exchange, taken] = measureTimedValue { exchanges.execute(call) }

                exchange shouldBe timedOut
                taken shouldBeLessThan SOON
            }
        }

        test("leaves room for a retry that fits") {
            val exchanges = Exchanges { respond(content = "", status = HttpStatusCode.ServiceUnavailable) }

            exchanges.execute(pets.change { timeout(request = 1.minutes) }).shouldBeInstanceOf<Exchange.Answered>()
            exchanges.requests.size shouldBe ATTEMPTS
        }
    }

    context("the pause between two reads") {
        listOf(null, ContentCoding.Gzip).forEach { coding ->
            test("ends a silent answer on an engine that does not measure it, coded as ${coding?.token ?: PLAIN}") {
                val exchanges = silent(coding)

                exchanges.execute(quiet) shouldBe timedOut
                val events = exchanges.withClient { client -> client.lines(quiet).toList() }

                events.last() shouldBe StreamEvent.Ended(timedOut)
                events.size shouldBe (1.takeIf { coding != null } ?: SILENT_EVENTS)
            }
        }

        test("makes events connect again") {
            val exchanges = silent(coding = null)
            val again = reconnection {
                maxReconnects = 1
                delay = 1.milliseconds
            }

            val events = exchanges.withClient { client -> client.events(quiet, again).toList() }

            events.last() shouldBe StreamEvent.Ended(timedOut)
            exchanges.requests.size shouldBe 2
        }

        test("ends a call whose answer never starts") {
            val exchanges = Exchanges(configure = { isDefaultResilience = false }) { awaitCancellation() }

            exchanges.execute(quiet) shouldBe timedOut
            exchanges.withClient { client -> client.lines(quiet).toList() } shouldBe
                listOf(StreamEvent.Ended(timedOut))
        }

        test("leaves a stream open that sends often enough, however long it takes") {
            val exchanges = Exchanges { respond(steady()) }
            val patient = pets.change { timeout(socket = PAUSE) }

            val events = exchanges.withClient { client -> client.lines(patient).toList() }

            events.size shouldBe LINES + 1
            val ended = events.last().shouldBeInstanceOf<StreamEvent.Ended>()
            ended.exchange.shouldBeInstanceOf<Exchange.Answered>()
        }
    }
})
