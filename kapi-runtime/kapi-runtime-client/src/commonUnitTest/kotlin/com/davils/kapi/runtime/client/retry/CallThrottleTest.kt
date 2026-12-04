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

import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.core.response.headersOf
import com.davils.kontinuity.core.Environment
import com.davils.kontinuity.core.ResilienceKind
import com.davils.kontinuity.core.environment
import com.davils.kontinuity.policy.resilience
import com.davils.kore.core.concurrency.Criticality
import com.davils.kore.core.random.Entropy
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private const val CALLS: Int = 4

private const val TOO_MANY: Int = 429

private const val UNAVAILABLE: Int = 503

private const val MULTIPLIER: Double = 1.5

private const val PETS: String = "pets"

private val accepted: List<Int> = listOf(200, 404, 500, 502, 504)

private val drawingLow: Environment = environment { entropy(Entropy { 0L }) }

private fun answered(status: Int): Exchange.Answered =
    Exchange.Answered(status = status, headers = headersOf(emptyMap()), content = ByteString())

private fun throttled(throttle: CallThrottle, status: HttpStatusCode): Exchanges = Exchanges(configure = {
    isDefaultResilience = false
    protection = resilience("pets", drawingLow) { stage(throttle) }
}) { respond(content = "", status = status) }

private fun marked(criticality: Criticality): Call = apiCall(operation = "listPets", method = "GET") {
    path("/pets")
    this.criticality = criticality
}

class CallThrottleTest : FunSpec({
    context("a throttle of calls") {
        test("rejects calls locally once the server refuses them for overload, without sending them") {
            val throttle = CallProtection.throttle(name = PETS, environment = drawingLow)
            val exchanges = throttled(throttle, HttpStatusCode.ServiceUnavailable)
            val results = List(CALLS) { exchanges.execute(pets) }

            results.first().shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
            val rejected = results.last().shouldBeInstanceOf<Exchange.Failed>().failure
            rejected.shouldBeInstanceOf<CallFailure.Rejected>().reason shouldBe ResilienceKind.Throttle.id
            exchanges.requests.size shouldBe 1
            (throttle.throttle.probability > 0.0) shouldBe true
        }

        test("lets every call through while the server accepts them, its own errors included") {
            listOf(HttpStatusCode.OK, HttpStatusCode.NotFound, HttpStatusCode.InternalServerError).forEach { status ->
                val throttle = CallProtection.throttle(name = PETS, environment = drawingLow)
                val exchanges = throttled(throttle, status)
                repeat(CALLS) { exchanges.execute(pets) }

                exchanges.requests.size shouldBe CALLS
                throttle.throttle.probability shouldBe 0.0
            }
        }

        test("never rejects a call of critical-plus locally, but counts it") {
            val throttle = CallProtection.throttle(name = PETS, environment = drawingLow)
            val exchanges = throttled(throttle, HttpStatusCode.TooManyRequests)
            repeat(CALLS) { exchanges.execute(marked(Criticality.CriticalPlus)) }

            exchanges.requests.size shouldBe CALLS
            throttle.throttle.snapshot().requests shouldBe CALLS.toLong()
            exchanges.execute(marked(Criticality.Sheddable)).shouldBeInstanceOf<Exchange.Failed>()
        }

        test("asks its own predicate, and counts an answer whose predicate fails as accepted") {
            val strict = CallProtection.throttle(
                name = PETS,
                isRejection = { answer -> answer.status >= 500 },
                environment = drawingLow,
            )
            val failing = CallProtection.throttle(
                name = PETS,
                isRejection = { error("broken") },
                environment = drawingLow,
            )
            val strictExchanges = throttled(strict, HttpStatusCode.InternalServerError)
            val failingExchanges = throttled(failing, HttpStatusCode.ServiceUnavailable)
            repeat(CALLS) {
                strictExchanges.execute(pets)
                failingExchanges.execute(pets)
            }

            strictExchanges.requests.size shouldBe 1
            failingExchanges.requests.size shouldBe CALLS
        }

        test("counts what is no attempt of a call as accepted, and passes on what it returns") {
            val throttle = CallProtection.throttle(name = "plain", environment = drawingLow)

            throttle.execute { "value" } shouldBe "value"
            throttle.throttle.probability shouldBe 0.0
        }

        test("is a stage of kontinuity named after its throttle") {
            val throttle = CallProtection.throttle(name = PETS, multiplier = MULTIPLIER, window = 1.minutes)

            throttle.name.toString() shouldBe PETS
            throttle.kind shouldBe ResilienceKind.Throttle
            throttle.throttle.config.multiplier shouldBe MULTIPLIER
            throttle.throttle.config.window shouldBe 1.minutes
            throttle.toString() shouldContain "pets"
        }

        test("refuses a multiplier or a window out of the bounds of kontinuity") {
            shouldThrow<ValidationException> { CallProtection.throttle(name = PETS, multiplier = 0.5) }
            shouldThrow<ValidationException> { CallProtection.throttle(name = PETS, window = Duration.ZERO) }
            shouldThrow<IllegalArgumentException> { CallProtection.throttle(name = "not a name") }
        }

        test("treats too many requests and service unavailable as overload, and nothing else") {
            CallProtection.isOverloaded(answered(TOO_MANY)) shouldBe true
            CallProtection.isOverloaded(answered(UNAVAILABLE)) shouldBe true
            accepted.forEach { status ->
                CallProtection.isOverloaded(answered(status)) shouldBe false
            }
        }

        test("takes the default window of two minutes") {
            val throttle = CallProtection.throttle(name = PETS)

            throttle.throttle.config.window shouldBe 2.minutes
        }
    }
})
