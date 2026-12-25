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

import com.davils.kapi.runtime.client.oauth.fixture.Jwts
import com.davils.kapi.runtime.client.oauth.fixture.TokenServer
import com.davils.kapi.runtime.client.oauth.fixture.error
import com.davils.kapi.runtime.client.oauth.fixture.granted
import com.davils.kapi.runtime.client.oauth.fixture.json
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val CALLERS: Int = 5

private const val TRIES: Int = 3

private const val AUTHORIZE: String = "https://login.example.com/authorize"

private const val DEVICE: String = "https://login.example.com/device"

private const val REVOKE: String = "https://login.example.com/revoke"

private const val REDIRECT: String = "app:/callback"

private const val FIRST: String = "r1"

private const val SECOND: String = "r2"

private const val SHORT: String = ""","expires_in":60"""

private const val DEVICE_ANSWER: String = """{"device_code":"d1","user_code":"U","interval":0,"expires_in":600,""" +
    """"verification_uri":"https://login.example.com/activate"}"""

private val basic: ClientAuthentication = ClientAuthentication.SecretBasic(Secret("s"))

private val pause: Duration = 50.milliseconds

private fun rotated(token: String): String = ""","refresh_token":"$token""""

private fun refreshing(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): TokenServer =
    TokenServer(
        configure = {
            revocationUrl = REVOKE
            grant = Grant.RefreshToken(Secret(FIRST))
        },
        answer = answer,
    )

private fun signingIn(redirect: AuthorizationRedirect): TokenServer = TokenServer(
    configure = {
        authorizationUrl = AUTHORIZE
        grant = Grant.AuthorizationCode(REDIRECT, redirect)
    },
)

private fun CoroutineScope.asking(source: OAuthTokens): Deferred<Secret?> =
    async(start = CoroutineStart.UNDISPATCHED) { source.token() }

private suspend fun together(source: OAuthTokens): List<Secret?> =
    coroutineScope { List(CALLERS) { asking(source) }.awaitAll() }

private fun answerTo(request: AuthorizationRequest): AuthorizationResponse =
    AuthorizationResponse(code = Secret("c"), state = request.state)

class OAuthSharingTest : FunSpec({
    context("a caller that is cancelled while a token is renewed") {
        test("loses neither the token nor the rotated refresh token of the others").config(timeout = 20.seconds) {
            val asked = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Unit>()
            val tokens = refreshing {
                asked.complete(Unit)
                gate.await()
                granted("t1", more = rotated(SECOND))
            }

            tokens.withTokens { source ->
                coroutineScope {
                    val caller = launch { source.token() }
                    asked.await()
                    caller.cancelAndJoin()
                }
                gate.complete(Unit)

                source.token() shouldBe Secret("t1")
                source.grant.value shouldBe Grant.RefreshToken(Secret(SECOND))
            }

            tokens.requests.size shouldBe 1
        }
    }

    context("a rotated refresh token") {
        listOf(
            """{"access_token":"x","token_type":"mac","refresh_token":"$SECOND"}""",
            """{"refresh_token":"$SECOND"}""",
        ).forEach { unusable ->
            test("is kept although the access token next to it is refused: $unusable") {
                val answers = ArrayDeque(listOf(unusable, """{"access_token":"t2","token_type":"Bearer"}"""))
                val tokens = refreshing { json(answers.removeFirst()) }

                tokens.withTokens { source -> listOf(source.token(), source.token()) } shouldBe
                    listOf(null, Secret("t2"))

                Jwts.fields(tokens.forms.last())["refresh_token"] shouldBe SECOND
            }
        }
    }

    context("callers at the same time without a token") {
        test("share one request that fails slowly").config(timeout = 20.seconds) {
            val tokens = refreshing {
                delay(pause)
                respond(content = "", status = HttpStatusCode.ServiceUnavailable)
            }

            tokens.withTokens { source -> together(source) } shouldBe List(CALLERS) { null }

            tokens.requests.size shouldBe 1
        }

        test("share one request that gets no answer").config(timeout = 20.seconds) {
            val tokens = TokenServer(configure = {
                authentication = basic
                timeout = pause
            }) { awaitCancellation() }

            tokens.withTokens { source -> together(source) } shouldBe List(CALLERS) { null }

            tokens.requests.size shouldBe 1
        }

        test("keep waiting for it when one of them runs out of time").config(timeout = 20.seconds) {
            val gate = CompletableDeferred<Unit>()
            val tokens = refreshing {
                gate.await()
                granted("t1")
            }

            tokens.withTokens { source ->
                coroutineScope {
                    val impatient = async(start = CoroutineStart.UNDISPATCHED) {
                        withTimeoutOrNull(pause) { source.token() }
                    }
                    val patient = asking(source)
                    impatient.await() shouldBe null
                    gate.complete(Unit)
                    patient.await() shouldBe Secret("t1")
                }
            }

            tokens.requests.size shouldBe 1
        }

        test("share the discovery of the issuer that fails").config(timeout = 20.seconds) {
            val tokens = TokenServer(configure = {
                tokenUrl = ""
                issuer = "https://login.example.com"
                authentication = basic
            }) {
                delay(pause)
                respond(content = "", status = HttpStatusCode.ServiceUnavailable)
            }

            tokens.withTokens { source ->
                coroutineScope {
                    List(CALLERS) { async(start = CoroutineStart.UNDISPATCHED) { source.metadata() } }.awaitAll()
                }
            }

            tokens.requests.size shouldBe 1
        }
    }

    context("an endpoint that keeps failing") {
        test("is left alone for a pause after the second failure in a row") {
            val clock = TestTimeSource()
            val tokens = TokenServer(configure = {
                authentication = basic
                timeSource = clock
            }) { respond(content = "", status = HttpStatusCode.ServiceUnavailable) }

            tokens.withTokens { source ->
                repeat(CALLERS) { source.token() shouldBe null }
                tokens.requests.size shouldBe 2
                clock += 3.seconds
                repeat(CALLERS) { source.token() }
            }

            tokens.requests.size shouldBe TRIES
        }

        test("is asked every time while it refuses for a reason that does not pass") {
            val tokens = TokenServer(configure = { authentication = basic }) { error("invalid_client") }

            tokens.withTokens { source -> repeat(CALLERS) { source.token() } }

            tokens.requests.size shouldBe CALLERS
        }
    }

    context("a user who signs in") {
        test("is asked once by callers at the same time, also when the user refuses").config(timeout = 20.seconds) {
            val windows = mutableListOf<AuthorizationRequest>()
            val tokens = signingIn { request ->
                windows += request
                delay(pause)
                null
            }

            tokens.withTokens { source -> together(source) } shouldBe List(CALLERS) { null }

            windows.size shouldBe 1
        }

        test("may take longer than the time of the call that asked").config(timeout = 20.seconds) {
            val gate = CompletableDeferred<Unit>()
            val windows = mutableListOf<AuthorizationRequest>()
            val tokens = signingIn { request ->
                windows += request
                gate.await()
                answerTo(request)
            }

            tokens.withTokens { source ->
                withTimeoutOrNull(pause) { source.token() } shouldBe null
                gate.complete(Unit)
                source.token() shouldBe Secret("t1")
            }

            windows.size shouldBe 1
        }

        test("is asked anew once every caller gave up").config(timeout = 20.seconds) {
            val asked = CompletableDeferred<Unit>()
            val abandoned = CompletableDeferred<Unit>()
            val tokens = signingIn { request ->
                if (asked.complete(Unit)) {
                    try {
                        awaitCancellation()
                    } finally {
                        abandoned.complete(Unit)
                    }
                }
                answerTo(request)
            }

            tokens.withTokens { source ->
                coroutineScope {
                    val caller = launch { source.token() }
                    asked.await()
                    caller.cancelAndJoin()
                }
                abandoned.await()
                delay(pause)
                source.token() shouldBe Secret("t1")
            }
        }
    }

    context("a revocation") {
        test("does not wait for a user at a device").config(timeout = 20.seconds) {
            val shown = CompletableDeferred<Unit>()
            val tokens = TokenServer(configure = {
                deviceAuthorizationUrl = DEVICE
                revocationUrl = REVOKE
                grant = Grant.DeviceCode(prompt = { _ -> shown.complete(Unit) }, minimumInterval = 1.minutes)
            }) { json(DEVICE_ANSWER) }

            tokens.withTokens { source ->
                coroutineScope {
                    val caller = asking(source)
                    shown.await()
                    withTimeoutOrNull(5.seconds) { source.revoke() } shouldBe Revocation.NothingHeld
                    caller.cancelAndJoin()
                }
            }
        }

        test("waits for a renewal and revokes the refresh token it brought").config(timeout = 20.seconds) {
            val asked = CompletableDeferred<Unit>()
            val gate = CompletableDeferred<Unit>()
            val tokens = refreshing { request ->
                asked.complete(Unit)
                gate.await()
                val isRevocation = request.url.toString() == REVOKE
                respond("", HttpStatusCode.OK).takeIf { isRevocation } ?: granted("t1", more = rotated(SECOND))
            }

            tokens.withTokens { source ->
                coroutineScope {
                    val caller = asking(source)
                    asked.await()
                    val revocation = async(start = CoroutineStart.UNDISPATCHED) { source.revoke() }
                    gate.complete(Unit)
                    caller.await() shouldBe Secret("t1")
                    revocation.await() shouldBe Revocation.Revoked
                }
            }

            Jwts.fields(tokens.forms.last())["token"] shouldBe SECOND
        }
    }

    context("a source whose HttpClient is closed") {
        test("hands out no token, and its caller goes on") {
            val sources = mutableListOf<OAuthTokens>()
            TokenServer(configure = { authentication = basic }).withTokens { source -> sources += source }

            sources.single().token() shouldBe null
        }
    }

    context("a token that expires while callers share the source") {
        test("is renewed by one request").config(timeout = 20.seconds) {
            val clock = TestTimeSource()
            val tokens = TokenServer(configure = {
                authentication = basic
                timeSource = clock
            }) { granted("t1", more = SHORT) }

            tokens.withTokens { source ->
                together(source)
                clock += 1.minutes
                together(source)
            }

            tokens.requests.size shouldBe 2
        }
    }
})
