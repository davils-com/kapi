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

import com.davils.kapi.runtime.client.oauth.fixture.TOKEN_URL
import com.davils.kapi.runtime.client.oauth.fixture.TokenServer
import com.davils.kapi.runtime.client.oauth.fixture.error
import com.davils.kapi.runtime.client.oauth.fixture.granted
import com.davils.kapi.runtime.client.oauth.fixture.json
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val HOST: String = "https://login.example.com"

private const val DEVICE: String = "$HOST/device"

private const val PENDING: String = "authorization_pending"

private const val POLLS: Int = 4

private fun deviceAnswer(interval: Int, expiresIn: String = "600"): String =
    """{"device_code":"d1","user_code":"U","verification_uri":"$HOST/activate","expires_in":$expiresIn,""" +
        """"interval":$interval}"""

private fun polling(
    grant: Grant.DeviceCode,
    device: String = deviceAnswer(interval = 0),
    poll: suspend MockRequestHandleScope.() -> HttpResponseData,
): TokenServer = TokenServer(
    configure = {
        deviceAuthorizationUrl = DEVICE
        this.grant = grant
    },
) { request -> json(device).takeIf { request.url.toString() == DEVICE } ?: poll() }

private fun quick(maxWait: Duration = 1.minutes): Grant.DeviceCode =
    Grant.DeviceCode(prompt = { _ -> }, maxWait = maxWait, minimumInterval = 1.milliseconds)

private val outages: Map<String, suspend MockRequestHandleScope.() -> HttpResponseData> = mapOf(
    "a connection that breaks" to { throw IOException("down") },
    "a status of 503" to { respond(content = "", status = HttpStatusCode.ServiceUnavailable) },
    "a status of 429" to { respond(content = "", status = HttpStatusCode.TooManyRequests) },
)

private fun signingIn(issuer: String?): Grant.AuthorizationCode = Grant.AuthorizationCode("app:/cb") { request ->
    AuthorizationResponse(code = Secret("c"), state = request.state, issuer = issuer)
}

class OAuthSignInTest : FunSpec({
    context("a device whose user signs in") {
        outages.forEach { [name, outage] ->
            test("is asked about again after $name").config(timeout = 20.seconds) {
                val pending: suspend MockRequestHandleScope.() -> HttpResponseData = { error(PENDING) }
                val granting: suspend MockRequestHandleScope.() -> HttpResponseData = { granted("t1") }
                val answers = ArrayDeque(listOf(pending, outage, pending, granting))
                val tokens = polling(quick()) {
                    val answer = answers.removeFirst()
                    answer()
                }

                tokens.withTokens { source -> source.token() } shouldBe Secret("t1")

                tokens.requests.size shouldBe POLLS + 1
            }
        }

        test("is waited for no longer than maxWait, whatever interval the server names").config(timeout = 20.seconds) {
            val tokens = polling(grant = quick(100.milliseconds), device = deviceAnswer(interval = 600)) {
                error(PENDING)
            }

            tokens.withTokens { source ->
                withTimeoutOrNull(10.seconds) { source.token() ?: "none" }
            } shouldBe "none"
        }

        test("gets a code whose lifetime has decimal places") {
            val tokens = polling(grant = quick(), device = deviceAnswer(interval = 0, expiresIn = "600.0")) {
                granted("t1")
            }

            tokens.withTokens { source -> source.token() } shouldBe Secret("t1")
        }
    }

    context("an authorization response without iss") {
        test("is refused while the metadata of the issuer cannot be read") {
            listOf(null to null, HOST to Secret("t1")).forEach { [returned, expected] ->
                val tokens = TokenServer(configure = {
                    issuer = HOST
                    authorizationUrl = "$HOST/authorize"
                    grant = signingIn(returned)
                }) { request ->
                    val isMetadata = "/.well-known/" in request.url.encodedPath
                    respond(content = "", status = HttpStatusCode.ServiceUnavailable).takeIf { isMetadata }
                        ?: granted("t1")
                }

                tokens.withTokens { source -> source.token() } shouldBe expected
            }
        }

        test("is accepted when the metadata do not promise one") {
            val document = """{"issuer":"$HOST","token_endpoint":"$TOKEN_URL"}"""
            val tokens = TokenServer(configure = {
                issuer = HOST
                authorizationUrl = "$HOST/authorize"
                grant = signingIn(issuer = null)
            }) { request ->
                json(document).takeIf { "/.well-known/" in request.url.encodedPath } ?: granted("t1")
            }

            tokens.withTokens { source -> source.token() } shouldBe Secret("t1")
        }
    }
})
