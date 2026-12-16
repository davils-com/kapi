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

import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.RecordingLogger
import com.davils.kapi.runtime.client.fixture.pets
import com.davils.kapi.runtime.client.retry.CallProtection
import com.davils.kapi.runtime.client.stream.bytes
import com.davils.kontinuity.circuitbreaker.circuitBreaker
import com.davils.kontinuity.circuitbreaker.countBased
import com.davils.kontinuity.policy.Policy
import com.davils.kontinuity.policy.resilience
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainKey
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.toList
import kotlinx.io.IOException

private const val WINDOW: Int = 2

private const val FAILING_CALLS: Int = 40

private const val BREAKER_CALLS: Int = 120

private const val CLIENT: String = "client"

private const val RETRIED: String = "A call is sent again after an attempt that failed."

private const val REFUSED: String = "The protection of the client refused a call."

private const val ABORTED: String = "A stream ended before its last event."

private fun breaking(): Policy = resilience("pets-protection") {
    circuitBreaker(
        circuitBreaker("pets-breaker") {
            results = CallProtection.results
            slidingWindow = countBased(WINDOW)
            minimumNumberOfCalls = WINDOW
        },
    )
}

private suspend fun retriedOnce(logger: RecordingLogger): Exchange {
    var answers = 0
    val exchanges = Exchanges(configure = { this.logger = logger }) {
        answers += 1
        val status = HttpStatusCode.BadGateway.takeIf { answers == 1 } ?: HttpStatusCode.OK
        respond(content = "[]", status = status)
    }
    return exchanges.execute(pets)
}

class ClientLoggingTest : FunSpec({
    test("writes a retried attempt as a warning of the child client, with the API, the operation and the attempt") {
        val logger = RecordingLogger()

        retriedOnce(logger).shouldBeAnswered()

        val record = logger.records.single { written -> written.event.message == RETRIED }
        record.logger shouldBe CLIENT
        record.level shouldBe LogLevel.Warn
        record.fields shouldBe mapOf(
            "kapi.occurrences" to "1",
            "kapi.api" to "\"api\"",
            "kapi.operation" to "\"listPets\"",
            "kapi.attempt" to "2",
        )
    }

    test("writes a call the protection refuses, without the URL or a header") {
        val logger = RecordingLogger()
        val exchanges = Exchanges(configure = {
            this.logger = logger
            protection = breaking()
            isDefaultResilience = false
        }) { respond(content = "", status = HttpStatusCode.ServiceUnavailable) }

        val answers = exchanges.withClient { client -> List(WINDOW + 1) { client.execute(pets) } }

        answers.last() shouldBe Exchange.Failed(CallFailure.Rejected("circuit-breaker"))
        val record = logger.records.single { written -> written.event.message == REFUSED }
        record.fields shouldContainKey "kapi.reason"
        record.fields shouldNotContainKey "url.full"
        record.toString() shouldNotContain "api.example.com"
    }

    test("hands the child resilience to the default protection, which writes the transitions of its breaker") {
        val logger = RecordingLogger()
        val exchanges = Exchanges(configure = {
            this.logger = logger
            isDefaultResilience = false
        }) { respond(content = "", status = HttpStatusCode.ServiceUnavailable) }

        exchanges.withClient { client -> repeat(BREAKER_CALLS) { client.execute(pets) } }

        logger.records.any { written -> written.logger.startsWith("resilience") } shouldBe true
    }

    test("writes a stream that ends before its last event") {
        val logger = RecordingLogger()
        val exchanges = Exchanges(configure = { this.logger = logger }) { throw IOException("down") }

        exchanges.withClient { client -> client.bytes(pets).toList() }

        val record = logger.records.single { written -> written.event.message == ABORTED }
        record.fields["kapi.failure"] shouldBe "\"Unreachable\""
    }

    test("writes nothing for calls that succeed, and nothing at all without a logger") {
        val logger = RecordingLogger()

        val exchanges = Exchanges(configure = { this.logger = logger })
        exchanges.execute(pets).shouldBeAnswered()
        retriedOnce(RecordingLogger(threshold = LogLevel.Error)).shouldBeAnswered()

        logger.records.shouldBeEmpty()
        Exchanges().withClient { client -> client.settings.logger } shouldBe Logger.None
    }

    test("writes a repeated record only at its powers of two") {
        val logger = RecordingLogger()
        val exchanges = Exchanges(configure = {
            this.logger = logger
            protection = breaking()
            isDefaultResilience = false
        }) { respond(content = "", status = HttpStatusCode.ServiceUnavailable) }

        exchanges.withClient { client -> repeat(FAILING_CALLS) { client.execute(pets) } }

        val counts = logger.records.filter { written -> written.event.message == REFUSED }
        counts.map { written -> written.fields["kapi.occurrences"] } shouldContainExactly
            listOf("1", "2", "4", "8", "16", "32")
    }
})

private fun Exchange.shouldBeAnswered() {
    (this as? Exchange.Answered)?.status shouldBe HttpStatusCode.OK.value
}
