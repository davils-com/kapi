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
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val READ: String = "orders:read"

private const val WRITE: String = "orders:write"

private const val REFRESH: String = "refresh_token"

private const val EXPIRIES: Int = 3

private const val SCOPED: String =
    """{"access_token":"t1","token_type":"Bearer","expires_in":300,"refresh_token":"r1","scope":"$READ"}"""

private val basic: ClientAuthentication = ClientAuthentication.SecretBasic(Secret("s"))

private suspend fun fieldsOf(request: HttpRequestData): Map<String, String> =
    Jwts.fields(request.body.toByteArray().decodeToString())

private suspend fun MockRequestHandleScope.partly(request: HttpRequestData): HttpResponseData {
    val fields = fieldsOf(request)
    val isRefused = REFRESH in fields && WRITE in fields["scope"].orEmpty()
    val answer = granted("t1", more = ""","expires_in":300,"refresh_token":"r1","scope":"$READ"""")
    return error("invalid_scope").takeIf { isRefused } ?: answer
}

private fun refreshing(clock: TestTimeSource, more: String): TokenServer = TokenServer(
    configure = {
        timeSource = clock
        scopes = setOf(READ, WRITE)
        grant = Grant.RefreshToken(Secret("r0"))
    },
) { granted("t1", more = ""","expires_in":300$more""") }

class OAuthScopesTest : FunSpec({
    context("a server that grants a part of the scopes") {
        test("keeps handing out tokens over several expiries, and the application sees what it granted") {
            val clock = TestTimeSource()
            val tokens = TokenServer(
                configure = {
                    authorizationUrl = "https://login.example.com/authorize"
                    scopes = setOf(READ, WRITE)
                    timeSource = clock
                    grant = Grant.AuthorizationCode("app:/cb") { request ->
                        AuthorizationResponse(code = Secret("c"), state = request.state)
                    }
                },
                answer = { request -> partly(request) },
            )

            tokens.withTokens { source ->
                source.grantedScopes() shouldBe emptySet()
                repeat(EXPIRIES) {
                    source.token() shouldBe Secret("t1")
                    source.grantedScopes() shouldBe setOf(READ)
                    clock += 10.minutes
                }
            }

            val types = tokens.forms.map { form -> Jwts.fields(form)["grant_type"] }
            types shouldBe listOf("authorization_code", REFRESH, REFRESH)
        }

        test("is not asked for more by a refresh token of the settings once it said so") {
            val clock = TestTimeSource()
            val tokens = refreshing(clock, ""","scope":"$READ"""")

            tokens.withTokens { source ->
                source.token()
                clock += 10.minutes
                source.token()
            }

            tokens.forms.map { form -> Jwts.fields(form)["scope"] } shouldBe listOf("$READ $WRITE", READ)
        }

        test("granted what it was asked for when it names no scope") {
            listOf("", ""","scope":" """").forEach { more ->
                val tokens = refreshing(TestTimeSource(), more)

                tokens.withTokens { source ->
                    source.token()
                    source.grantedScopes()
                } shouldBe setOf(READ, WRITE)
            }
        }

        test("grants nothing any more once its token was rejected and no other one came") {
            val answers = ArrayDeque(listOf(HttpStatusCode.OK, HttpStatusCode.ServiceUnavailable))
            val tokens = TokenServer(configure = { authentication = basic }) {
                json(content = SCOPED, status = answers.removeFirst())
            }

            tokens.withTokens { source ->
                val token = source.token()
                val before = source.grantedScopes()
                listOf(before, source.refresh(token), source.grantedScopes())
            } shouldBe listOf(setOf(READ), false, emptySet<String>())
        }
    }

    context("a refresh token the server refuses for good") {
        listOf("invalid_grant", "invalid_scope", "unauthorized_client").forEach { code ->
            test("makes the source start again with its own grant: $code") {
                val clock = TestTimeSource()
                val tokens = TokenServer(configure = {
                    authentication = basic
                    timeSource = clock
                }) { request ->
                    error(code).takeIf { REFRESH in fieldsOf(request) }
                        ?: granted("t1", more = ""","expires_in":300,"refresh_token":"r1"""")
                }

                tokens.withTokens { source ->
                    source.token()
                    clock += 10.minutes
                    listOf(source.token(), source.token())
                } shouldBe listOf(null, Secret("t1"))
            }
        }

        test("makes the source start again when a bad request names no reason, and keeps the token that still lives") {
            val clock = TestTimeSource()
            val tokens = TokenServer(configure = {
                authentication = basic
                timeSource = clock
            }) { request ->
                json(content = "{}", status = HttpStatusCode.BadRequest).takeIf { REFRESH in fieldsOf(request) }
                    ?: json(SCOPED)
            }

            tokens.withTokens { source ->
                source.token()
                clock += 290.seconds
                listOf(source.token(), source.grantedScopes(), source.grant.value)
            } shouldBe listOf(Secret("t1"), setOf(READ), Grant.ClientCredentials)
        }

        test("is kept while the refusal may pass") {
            val clock = TestTimeSource()
            val answers = ArrayDeque(listOf(HttpStatusCode.OK, HttpStatusCode.ServiceUnavailable))
            val tokens = TokenServer(configure = {
                authentication = basic
                timeSource = clock
            }) {
                val content = """{"access_token":"t1","token_type":"Bearer","expires_in":300,"refresh_token":"r1"}"""
                json(content = content, status = answers.removeFirst())
            }

            tokens.withTokens { source ->
                source.token()
                clock += 10.minutes
                source.token()
                source.grant.value
            } shouldBe Grant.RefreshToken(Secret("r1"))
        }
    }
})
