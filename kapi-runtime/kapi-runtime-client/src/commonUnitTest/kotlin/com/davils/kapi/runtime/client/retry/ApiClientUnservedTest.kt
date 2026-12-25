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
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kontinuity.core.InstanceName
import com.davils.kontinuity.core.ResilienceKind
import com.davils.kontinuity.core.Stage
import com.davils.kontinuity.core.backoff.fixed
import com.davils.kontinuity.policy.Policy
import com.davils.kontinuity.policy.resilience
import com.davils.kontinuity.retry.retry
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.IOException
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration.Companion.milliseconds

private const val ATTEMPTS: Int = 3

private const val UNAVAILABLE: Int = 503

private const val CREATED: Int = 201

private const val REJECTION: String = "rejection"

private const val OVERLOAD: String = "overload"

private val post: Call = apiCall(operation = "addPet", method = "POST") { path("/pets") }

private val isUnserved: (Exchange.Answered) -> Boolean = { answered -> answered.headers[REJECTION] == OVERLOAD }

private fun retrying(): Policy = resilience("pets") {
    retry(CallRetry.retry(name = "pets-retry", maxAttempts = ATTEMPTS, backoff = fixed(1.milliseconds)))
}

private fun retryingEveryUnavailable(): Policy = resilience("pets") {
    retry(
        retry("blind-retry") {
            maxAttempts = ATTEMPTS
            backoff = fixed(1.milliseconds)
            results {
                failIf<Attempt> { attempt -> (attempt.exchange as? Exchange.Answered)?.status == UNAVAILABLE }
            }
        },
    )
}

private fun concurrently(): Policy = resilience("pets") {
    stage(
        object : Stage {
            override val name: InstanceName = InstanceName.of("twice")

            override val kind: ResilienceKind = ResilienceKind.Hedge

            override suspend fun <T> execute(block: suspend () -> T): T = coroutineScope {
                val first = async { block() }
                val second = async { block() }
                first.await().also { second.await() }
            }
        },
    )
}

private fun impatiently(arrived: Job): Policy = resilience("pets") {
    stage(
        object : Stage {
            override val name: InstanceName = InstanceName.of("impatient")

            override val kind: ResilienceKind = ResilienceKind.TimeLimiter

            override suspend fun <T> execute(block: suspend () -> T): T = coroutineScope {
                val first = async { block() }
                arrived.join()
                first.cancelAndJoin()
                block()
            }
        },
    )
}

private fun MockRequestHandleScope.rejected(): HttpResponseData = respond(
    content = "",
    status = HttpStatusCode.ServiceUnavailable,
    headers = headersOf(name = REJECTION, value = OVERLOAD),
)

private fun MockRequestHandleScope.unavailable(): HttpResponseData =
    respond(content = "", status = HttpStatusCode.ServiceUnavailable)

private fun MockRequestHandleScope.created(): HttpResponseData = respond(content = "", status = HttpStatusCode.Created)

private fun answers(
    vararg replies: MockRequestHandleScope.() -> HttpResponseData,
): suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData {
    val pending = ArrayDeque(replies.toList())
    return { pending.removeFirst()(this) }
}

private fun unserved(
    predicate: (Exchange.Answered) -> Boolean = isUnserved,
    policy: Policy = retrying(),
    answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
): Exchanges = Exchanges(
    configure = {
        resilience = policy
        unserved = predicate
    },
    answer = answer,
)

class ApiClientUnservedTest : FunSpec({
    context("a call its document marks as not idempotent, although its method is") {
        listOf("GET", "PUT", "DELETE").forEach { method ->
            val once = apiCall(operation = "takeNext", method = method) {
                path("/queue/head")
                isIdempotent = false
            }

            test("is sent once with $method after an answer that leaves open whether the server did the work") {
                val defaults = Exchanges { unavailable() }
                val marking = unserved { unavailable() }

                listOf(defaults, marking).forEach { exchanges ->
                    exchanges.execute(once).shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
                    exchanges.requests.size shouldBe 1
                }
            }

            test("is sent again with $method after an answer that proves the server did no work") {
                val exchanges = unserved(answer = answers({ rejected() }, { created() }))

                exchanges.execute(once).shouldBeInstanceOf<Exchange.Answered>().status shouldBe CREATED
                exchanges.requests.size shouldBe 2
            }
        }
    }

    context("a call that is not idempotent, of a client that marks unserved answers") {
        test("is sent again after every answer that proves the server did no work") {
            val exchanges = unserved(answer = answers({ rejected() }, { rejected() }, { created() }))

            exchanges.execute(post).shouldBeInstanceOf<Exchange.Answered>().status shouldBe CREATED
            exchanges.requests.size shouldBe ATTEMPTS
        }

        test("ends with the last unserved answer once the retry gives up") {
            val exchanges = unserved { rejected() }

            exchanges.execute(post).shouldBeInstanceOf<Exchange.Answered>().headers[REJECTION] shouldBe OVERLOAD
            exchanges.requests.size shouldBe ATTEMPTS
        }

        test("is not sent again after an answer the predicate does not accept") {
            val once = unserved { unavailable() }
            val twice = unserved(answer = answers({ rejected() }, { unavailable() }, { created() }))

            once.execute(post).shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
            twice.execute(post).shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
            once.requests.size shouldBe 1
            twice.requests.size shouldBe 2
        }

        test("is not sent again after a failure, even one that could not reach the server") {
            val exchanges = unserved { throw IOException("connection to api.example.com refused") }

            exchanges.execute(post) shouldBe Exchange.Failed(CallFailure.Unreachable("IOException"))
            exchanges.requests.size shouldBe 1
        }

        test("is not sent again when the predicate throws") {
            val exchanges = unserved(predicate = { error("broken") }) { rejected() }

            exchanges.execute(post).shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
            exchanges.requests.size shouldBe 1
        }

        test("is not sent again by a retry whose filter ignores whether the attempt is repeatable") {
            val exchanges = unserved(policy = retryingEveryUnavailable()) { unavailable() }
            val accepted = unserved(policy = retryingEveryUnavailable()) { rejected() }

            exchanges.execute(post).shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
            accepted.execute(post).shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
            exchanges.requests.size shouldBe 1
            accepted.requests.size shouldBe ATTEMPTS
        }

        test("is never in flight twice at once, even when a stage runs its attempts side by side") {
            val exchanges = unserved(policy = concurrently()) {
                delay(20.milliseconds)
                unavailable()
            }

            exchanges.execute(post).shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
            exchanges.requests.size shouldBe 1
        }

        test("is not sent again after a stage cancelled an attempt that may have reached the server") {
            val arrived = Job()
            val exchanges = unserved(policy = impatiently(arrived)) {
                arrived.complete()
                awaitCancellation()
            }

            exchanges.execute(post) shouldBe Exchange.Failed(CallFailure.TimedOut)
            exchanges.requests.size shouldBe 1
        }

        test("streaming an upload is sent once, outside of the policy") {
            val upload = apiCall(operation = "build", method = "POST") {
                path("/pets")
                upload(MediaType.OctetStream, flowOf("x".encodeToByteString()))
            }
            val exchanges = unserved { rejected() }

            exchanges.execute(upload).shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
            exchanges.requests.size shouldBe 1
        }
    }

    context("a call that is not idempotent, of a client that does not mark unserved answers") {
        test("is sent once, even after an answer that proves the server did no work") {
            val exchanges = Exchanges(configure = { resilience = retrying() }) { rejected() }

            exchanges.execute(post).shouldBeInstanceOf<Exchange.Answered>().status shouldBe UNAVAILABLE
            exchanges.requests.size shouldBe 1
        }
    }

    context("a retryable call of a client that marks unserved answers") {
        test("is retried after every transient answer, unserved or not") {
            val exchanges = unserved(answer = answers({ unavailable() }, { rejected() }, { created() }))

            exchanges.execute(pets).shouldBeInstanceOf<Exchange.Answered>().status shouldBe CREATED
            exchanges.requests.size shouldBe ATTEMPTS
        }
    }
})
