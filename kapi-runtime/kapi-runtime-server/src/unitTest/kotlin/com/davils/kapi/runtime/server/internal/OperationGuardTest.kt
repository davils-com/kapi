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

import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.problemOf
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.fixture.serveOne
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.OperationRateLimit
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.random.Entropy
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.post
import io.ktor.server.routing.Route
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val TOO_MANY: Int = 429
private const val UNAVAILABLE: Int = 503
private const val RETRY_AFTER: String = "Retry-After"
private const val LIMITED: String = "/limited"
private const val FREE: String = "/free"

private val entropies: List<Pair<Entropy, String>> = listOf(
    Entropy { 0L } to "1",
    Entropy { 1L shl 33 } to "2",
    Entropy { 2L shl 33 } to "3",
    Entropy { error("broken") } to "1",
    object : Entropy {
        override fun nextLong(): Long = 0L

        override fun nextInt(bound: Int): Int = 99
    } to "3",
    object : Entropy {
        override fun nextLong(): Long = 0L

        override fun nextInt(bound: Int): Int = -5
    } to "1",
)

private suspend fun retryAfterOf(entropy: Entropy): String? {
    val entered = CompletableDeferred<Unit>()
    val gate = CompletableDeferred<Unit>()
    val handler: suspend (Request) -> Reply = {
        entered.complete(Unit)
        gate.await()
        reply(OK)
    }
    var retryAfter: String? = null
    val settings: ServerSettingsBuilder.() -> Unit = {
        limits { maxConcurrentRequests = 1 }
        this.entropy = entropy
    }
    serveOne(handler = handler, settings = settings) {
        coroutineScope {
            val first = async { client.post(PROBE) }
            entered.await()
            retryAfter = client.post(PROBE).headers[RETRY_AFTER]
            gate.complete(Unit)
            first.await()
        }
    }
    return retryAfter
}

private fun probe(path: String, rateLimit: OperationRateLimit?): Operation =
    Operation(name = path.drop(1), method = "POST", path = path, rateLimit = rateLimit) { reply(OK) }

class OperationGuardTest : FunSpec({
    test("an operation serves no more requests at once than its limit and refuses the next one at once") {
        val entered = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val handler: suspend (Request) -> Reply = {
            entered.complete(Unit)
            gate.await()
            reply(OK)
        }
        serveOne(handler = handler, settings = { limits { maxConcurrentRequests = 1 } }) {
            coroutineScope {
                val first = async { client.post(PROBE) }
                entered.await()
                val second = client.post(PROBE)

                second.status.value shouldBe UNAVAILABLE
                problemOf(second).code shouldBe ServerCodes.OVERLOADED
                gate.complete(Unit)
                first.await().status.value shouldBe OK
            }
        }
    }

    test("an overloaded operation asks to come back after one to three seconds drawn from the entropy") {
        entropies.forEach { (entropy, expected) -> retryAfterOf(entropy) shouldBe expected }
    }

    test("a caller over the rate limit is answered with too many requests and the time to wait") {
        serveOne(handler = { reply(OK) }, settings = { rateLimit(requests = 1, per = 1.minutes) }) {
            client.post(PROBE).status.value shouldBe OK
            val limited = client.post(PROBE)

            limited.status.value shouldBe TOO_MANY
            limited.headers[RETRY_AFTER] shouldBe "60"
            problemOf(limited).code shouldBe ServerCodes.RATE_LIMITED
        }
    }

    test("an operation over its own rate limit is answered with too many requests, and others are not") {
        val routes: Route.() -> Unit = {
            operation(probe(LIMITED, OperationRateLimit(requests = 1, per = 30.seconds)))
            operation(probe(FREE, rateLimit = null))
        }
        serve(routes = routes) {
            client.post(LIMITED).status.value shouldBe OK
            val limited = client.post(LIMITED)

            limited.status.value shouldBe TOO_MANY
            limited.headers[RETRY_AFTER] shouldBe "30"
            problemOf(limited).code shouldBe ServerCodes.RATE_LIMITED
            repeat(times = 3) { client.post(FREE).status.value shouldBe OK }
        }
    }

    test("the rate limit of the server and the one of an operation both apply, and the stricter one wins") {
        val routes: Route.() -> Unit = {
            operation(probe(LIMITED, OperationRateLimit(requests = 5, per = 1.seconds)))
        }
        serve(settings = { rateLimit(requests = 1, per = 1.minutes) }, routes = routes) {
            client.post(LIMITED).status.value shouldBe OK
            client.post(LIMITED).headers[RETRY_AFTER] shouldBe "60"
        }
    }

    test("a server without a rate limit answers every request") {
        serveOne(handler = { reply(OK) }) {
            repeat(times = 3) { client.post(PROBE).status.value shouldBe OK }
        }
    }
})
