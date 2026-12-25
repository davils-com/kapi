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

package com.davils.kapi.runtime.client.retry

import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.internal.InstanceNames
import com.davils.kapi.runtime.client.stream.StreamEvent
import com.davils.kapi.runtime.client.stream.bytes
import com.davils.kapi.runtime.client.stream.events
import com.davils.kapi.runtime.client.stream.lines
import com.davils.kapi.runtime.core.response.headersOf
import com.davils.kontinuity.circuitbreaker.CircuitState
import com.davils.kontinuity.circuitbreaker.circuitBreaker
import com.davils.kontinuity.circuitbreaker.countBased
import com.davils.kontinuity.core.InstanceName
import com.davils.kontinuity.core.ResilienceKind
import com.davils.kontinuity.core.Stage
import com.davils.kontinuity.core.backoff.fixed
import com.davils.kontinuity.policy.Policy
import com.davils.kontinuity.policy.resilience
import com.davils.kontinuity.retry.retry
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteChannel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val BREAKER: String = "circuit-breaker"

private const val PETS_BREAKER: String = "pets-breaker"

private const val PROTECTION: String = "pets-protection"

private const val WINDOW: Int = 2

private const val ATTEMPTS: Int = 3

private const val LAST_SERVER_ERROR: Int = 599

private val WAIT: Duration = 20.milliseconds

private const val MANY: Int = 128

private const val NO_STATUS: Int = 600

private val addPet = apiCall(operation = "addPet", method = "POST") { path("/pets") }

private fun breaking(): Policy = resilience(PROTECTION) {
    circuitBreaker(
        circuitBreaker(PETS_BREAKER) {
            results = CallProtection.results
            slidingWindow = countBased(WINDOW)
            minimumNumberOfCalls = WINDOW
        },
    )
}

private fun retrying(): Policy = resilience("pets-retry") {
    retry(
        retry("pets-retry") {
            maxAttempts = ATTEMPTS
            backoff = fixed(1.milliseconds)
            results = CallRetry.results
        },
    )
}

private suspend fun ApiClient.executeAll(times: Int): List<Exchange> = List(times) { execute(addPet) }

private val rejected: StreamEvent<Nothing> =
    StreamEvent.Ended(Exchange.Failed(CallFailure.Rejected(BREAKER)))

private val streams: List<(ApiClient) -> Flow<StreamEvent<Any>>> = listOf(
    { client -> client.lines(pets) },
    { client -> client.events(pets) },
)

private fun observed(passed: Channel<Unit>): Policy = resilience(PROTECTION) {
    stage(
        object : Stage {
            override val name: InstanceName = InstanceName.of("observed")

            override val kind: ResilienceKind = ResilienceKind.Bulkhead

            override suspend fun <T> execute(block: suspend () -> T): T {
                val result = block()
                passed.send(Unit)
                return result
            }
        },
    )
}

class CallProtectionTest : FunSpec({
    context("the failures it records") {
        test("are unreachable servers, timeouts and server errors, never answers of 4xx") {
            CallProtection.isFailure(Attempt(pets, Exchange.Failed(CallFailure.TimedOut))) shouldBe true
            CallProtection.isFailure(Attempt(pets, Exchange.Failed(CallFailure.Rejected("bulkhead")))) shouldBe false
            val failed = listOf(HttpStatusCode.InternalServerError.value, HttpStatusCode.ServiceUnavailable.value)
            (failed + LAST_SERVER_ERROR).forEach { status ->
                CallProtection.isFailure(Attempt(pets, answered(status))) shouldBe true
            }
            val working = listOf(HttpStatusCode.OK, HttpStatusCode.NotFound, HttpStatusCode.TooManyRequests)
            (working.map(HttpStatusCode::value) + NO_STATUS).forEach { status ->
                CallProtection.isFailure(Attempt(pets, answered(status))) shouldBe false
            }
        }

        test("build a circuit breaker that counts attempts by them") {
            CallProtection.circuitBreaker(PETS_BREAKER).config.results shouldBe CallProtection.results
        }
    }

    context("a client") {
        test("protects every call by default and drops the protection when asked") {
            Exchanges().withClient { client -> client.settings.protection.shouldNotBeNull() }
            Exchanges(configure = { isDefaultProtection = false }).withClient { client ->
                client.settings.protection.shouldBeNull()
            }
        }

        test("stops sending a call that is not idempotent once the breaker opened, and sends it only once") {
            val exchanges = Exchanges(configure = {
                protection = breaking()
                resilience = retrying()
            }) { respond(content = "", status = HttpStatusCode.ServiceUnavailable) }

            val answers = exchanges.withClient { client -> client.executeAll(WINDOW + 1) }

            exchanges.requests.size shouldBe WINDOW
            answers.last() shouldBe Exchange.Failed(CallFailure.Rejected(BREAKER))
        }

        test("stops opening streams once the breaker opened, whichever kind of call opened it") {
            streams.forEach { stream ->
                val exchanges = Exchanges(configure = { protection = breaking() }) {
                    respond(content = "", status = HttpStatusCode.ServiceUnavailable)
                }

                val events = exchanges.withClient { client -> List(WINDOW + 1) { stream(client).last() } }
                val mixed = exchanges.withClient { client ->
                    client.executeAll(WINDOW)
                    stream(client).last()
                }

                exchanges.requests.size shouldBe WINDOW * 2
                events.last() shouldBe rejected
                mixed shouldBe rejected
            }
        }

        test("judges a stream by the head of its answer, not by its end") {
            val body = ByteChannel()
            val passed = Channel<Unit>(Channel.UNLIMITED)
            val exchanges = Exchanges(configure = { protection = observed(passed) }) { respond(body) }

            exchanges.withClient { client ->
                val reading = launch { client.bytes(pets).collect { event -> check(event is StreamEvent.Item) } }

                passed.receive()
                reading.isActive shouldBe true
                reading.cancelAndJoin()
            }
        }

        test("counts a call the client refused itself neither for nor against the server") {
            val refused = listOf(
                pets.change { security(listOf(SecurityUse("missing", CredentialPlacement.Bearer))) },
                pets.change { destination("http://169.254.1.1/x") },
            )
            val exchanges = Exchanges(configure = { protection = breaking() }) {
                respond(content = "", status = HttpStatusCode.ServiceUnavailable)
            }

            val last = exchanges.withClient { client ->
                repeat(WINDOW) {
                    refused.forEach { call ->
                        client.execute(call).shouldBeInstanceOf<Exchange.Failed>()
                        val events = client.lines(call).toList()
                        events.single().shouldBeInstanceOf<StreamEvent.Ended>()
                    }
                    client.execute(addPet)
                }
                client.execute(addPet)
            }

            exchanges.requests.size shouldBe WINDOW
            last shouldBe Exchange.Failed(CallFailure.Rejected(BREAKER))
        }

        test("does not close a half open breaker with calls the client refused itself") {
            val unmet = pets.change { security(listOf(SecurityUse("missing", CredentialPlacement.Bearer))) }
            val breaker = circuitBreaker(PETS_BREAKER) {
                results = CallProtection.results
                slidingWindow = countBased(WINDOW)
                minimumNumberOfCalls = WINDOW
                permittedCallsInHalfOpenState = WINDOW
                waitInOpenState = fixed(1.milliseconds)
            }
            val exchanges = Exchanges(configure = { protection = resilience(PROTECTION) { circuitBreaker(breaker) } }) {
                respond(content = "", status = HttpStatusCode.ServiceUnavailable)
            }

            exchanges.withClient { client ->
                client.executeAll(WINDOW)
                delay(WAIT)
                repeat(WINDOW * 2) { client.execute(unmet) }
            }

            breaker.state shouldBe CircuitState.HalfOpen
        }

        test("does not count a call no request can be made of against the server") {
            val reserved = addPet.change { header(name = "Upgrade", value = "x") }
            val exchanges = Exchanges(configure = { protection = breaking() })

            exchanges.withClient { client ->
                val unsent = List(WINDOW) { client.execute(reserved) }

                unsent shouldBe List(WINDOW) { Exchange.Failed(CallFailure.Unsent("request")) }
                client.execute(pets).shouldBeInstanceOf<Exchange.Answered>()
            }
        }

        test("names its default policies after itself") {
            val exchanges = Exchanges(configure = { name = "mail" })

            exchanges.withClient { client ->
                val policies = listOf(client.settings.protection, client.settings.resilience)
                val names = policies.map { policy -> policy?.run { name.toString() } }

                names shouldBe listOf("kapi-client-protection.mail", "kapi-client.mail")
            }
            InstanceNames.of(kind = "breaker", client = "a".repeat(MANY)) shouldBe "breaker"
        }

        test("lets every attempt of a retried call pass the protection") {
            val exchanges = Exchanges(configure = {
                protection = breaking()
                resilience = retrying()
            }) { respond(content = "", status = HttpStatusCode.ServiceUnavailable) }

            val answer = exchanges.withClient { client -> client.execute(pets) }

            exchanges.requests.size shouldBe WINDOW
            answer shouldBe Exchange.Failed(CallFailure.Rejected(BREAKER))
        }
    }
})

private fun answered(status: Int): Exchange =
    Exchange.Answered(status = status, headers = headersOf(emptyMap()), content = ByteString())
