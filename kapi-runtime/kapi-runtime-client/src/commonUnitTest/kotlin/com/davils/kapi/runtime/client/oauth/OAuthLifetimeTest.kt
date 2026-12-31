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

package com.davils.kapi.runtime.client.oauth

import com.davils.kapi.runtime.client.oauth.fixture.TokenServer
import com.davils.kapi.runtime.client.oauth.fixture.error
import com.davils.kapi.runtime.client.oauth.fixture.granted
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val LIFETIME: String = ""","expires_in":300"""

private const val CALLS: Int = 5

private val basic: ClientAuthentication = ClientAuthentication.SecretBasic(Secret("s"))

private fun once(
    clock: TestTimeSource,
    more: String = LIFETIME,
    later: suspend MockRequestHandleScope.() -> HttpResponseData,
): TokenServer {
    val answers = ArrayDeque(listOf("t1"))
    return TokenServer(configure = {
        authentication = basic
        timeSource = clock
    }) { answers.removeFirstOrNull()?.let { token -> granted(token, more = more) } ?: later() }
}

private suspend fun requestsOf(expiresIn: String, wait: Duration): Int {
    val clock = TestTimeSource()
    val tokens = TokenServer(configure = {
        authentication = basic
        timeSource = clock
    }) { granted("t1", more = ""","expires_in":$expiresIn""") }
    tokens.withTokens { source ->
        repeat(CALLS) { source.token() }
        clock += wait
        source.token()
    }
    return tokens.requests.size
}

class OAuthLifetimeTest : FunSpec({
    context("a token that is still valid when its renewal fails") {
        test("is handed out until it expires, with a pause between the attempts") {
            val clock = TestTimeSource()
            val tokens = once(clock) { respond(content = "", status = HttpStatusCode.ServiceUnavailable) }

            tokens.withTokens { source ->
                source.token()
                clock += 271.seconds
                List(CALLS) { source.token() } shouldBe List(CALLS) { Secret("t1") }
                tokens.requests.size shouldBe 2
                clock += 28.seconds
                source.token() shouldBe Secret("t1")
                clock += 2.seconds
                source.token() shouldBe null
            }
        }

        test("does not make a call wait for an endpoint that hangs").config(timeout = 20.seconds) {
            val clock = TestTimeSource()
            val tokens = once(clock) { awaitCancellation() }

            tokens.withTokens { source ->
                source.token()
                clock += 271.seconds
                withTimeoutOrNull(10.seconds) { source.token() } shouldBe Secret("t1")
            }
        }

        test("is not handed out again once a server rejected it") {
            val clock = TestTimeSource()
            val tokens = once(clock) { error("invalid_client") }

            tokens.withTokens { source ->
                val rejected = source.token()
                listOf(source.refresh(rejected), source.token())
            } shouldBe listOf(false, null)
        }
    }

    test("a token can be looked at without asking for one") {
        val clock = TestTimeSource()
        val tokens = once(clock) { granted("t2") }

        tokens.withTokens { source ->
            source.heldToken() shouldBe null
            tokens.requests.size shouldBe 0
            source.token()
            source.heldToken() shouldBe Secret("t1")
            clock += 299.seconds
            source.heldToken() shouldBe null
        }
        tokens.requests.size shouldBe 1
    }

    context("a lifetime no longer than the leeway") {
        test("keeps the token for half of it") {
            requestsOf(expiresIn = "30", wait = 14.seconds) shouldBe 1
            requestsOf(expiresIn = "30", wait = 16.seconds) shouldBe 2
        }
    }

    context("a lifetime that is no whole number") {
        listOf("300.9", "3.0e2", "\"300.0\"").forEach { expiresIn ->
            test("is rounded down: $expiresIn") {
                requestsOf(expiresIn = expiresIn, wait = 269.seconds) shouldBe 1
                requestsOf(expiresIn = expiresIn, wait = 271.seconds) shouldBe 2
            }
        }

        listOf("\"soon\"", "true", "1e999", "[300]").forEach { expiresIn ->
            test("is a short one when it cannot be read: $expiresIn") {
                requestsOf(expiresIn = expiresIn, wait = 1.minutes) shouldBe 2
            }
        }

        test("is none when the server names it as null") {
            requestsOf(expiresIn = "null", wait = 1_000.minutes) shouldBe 1
        }
    }
})
