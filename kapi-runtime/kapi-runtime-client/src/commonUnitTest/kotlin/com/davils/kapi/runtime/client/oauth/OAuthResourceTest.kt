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
import com.davils.kapi.runtime.client.oauth.fixture.TOKEN_URL
import com.davils.kapi.runtime.client.oauth.fixture.TokenServer
import com.davils.kapi.runtime.client.oauth.fixture.Visitor
import com.davils.kapi.runtime.client.oauth.fixture.error
import com.davils.kapi.runtime.client.oauth.fixture.granted
import com.davils.kapi.runtime.client.oauth.fixture.json
import com.davils.kapi.runtime.core.security.Secret
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource

private const val RESOURCE: String = "https://api.example.com/mcp"

private const val ISSUER: String = "https://login.example.com"

private const val AUTHORIZE: String = "$ISSUER/authorize"

private const val FIELD: String = "resource"

private const val LASTING: String = ""","expires_in":300,"refresh_token":"r1""""

private val basic: ClientAuthentication = ClientAuthentication.SecretBasic(Secret("s"))

private fun metadata(more: String): String =
    """{"issuer":"$ISSUER","token_endpoint":"$TOKEN_URL","authorization_endpoint":"$AUTHORIZE"$more}"""

class OAuthResourceTest : FunSpec({
    context("the resource of the tokens") {
        test("is named when a person signs in, for the code and with every refresh") {
            val clock = TestTimeSource()
            val visitor = Visitor()
            val server = TokenServer(
                configure = {
                    authorizationUrl = AUTHORIZE
                    resource = RESOURCE
                    timeSource = clock
                    grant = visitor.grant
                },
            ) { granted(token = "t1", more = LASTING) }

            server.withTokens { source ->
                source.token()
                clock += 10.minutes
                source.token()
            }

            visitor.visited.map { fields -> fields[FIELD] } shouldBe listOf(RESOURCE)
            server.forms.map { form -> Jwts.fields(form)[FIELD] } shouldBe listOf(RESOURCE, RESOURCE)
        }

        test("is named for the client itself and for an exchange that names none") {
            val exchange = { named: String? ->
                Grant.TokenExchange(subject = { Secret("subject") }, resource = named)
            }

            listOf(Grant.ClientCredentials to RESOURCE, exchange(null) to RESOURCE, exchange("urn:x") to "urn:x")
                .forEach { [chosen, expected] ->
                    val server = TokenServer(
                        configure = {
                            authentication = basic
                            resource = RESOURCE
                            grant = chosen
                        },
                    ) { granted("t1") }

                    server.withTokens { source -> source.token() }

                    Jwts.fields(server.forms.single())[FIELD] shouldBe expected
                }
        }

        test("has to be an absolute URI without a fragment") {
            listOf("", "api", "$RESOURCE#part", "https://api.example.com/a b").forEach { identifier ->
                val server = TokenServer(
                    configure = {
                        authentication = basic
                        resource = identifier
                    },
                ) { granted("t1") }

                val failure = shouldThrow<ValidationException> { server.withTokens { source -> source.token() } }

                failure.report.violations.map { found -> found.code } shouldBe
                    listOf(OAuthViolationCodes.RESOURCE_INVALID)
            }
        }
    }

    context("a server that has to check PKCE") {
        listOf(
            ""","code_challenge_methods_supported":["plain","S256"]""" to 1,
            ""","code_challenge_methods_supported":["plain"]""" to 0,
            "" to 0,
        ).forEach { [more, visits] ->
            test("lets people sign in only if it says so: ${more.ifEmpty { "nothing" }}") {
                val visitor = Visitor(ISSUER)
                val server = TokenServer(
                    configure = {
                        issuer = ISSUER
                        isPkceRequired = true
                        grant = visitor.grant
                    },
                ) { request ->
                    json(metadata(more)).takeIf { "well-known" in request.url.toString() } ?: granted("t1")
                }

                val token = server.withTokens { source -> source.token() }

                visitor.visited.size shouldBe visits
                token shouldBe Secret("t1").takeIf { visits > 0 }
            }
        }
    }

    context("a token that needs further scopes") {
        test("is asked for with every scope so far, and the person signs in again") {
            val visitor = Visitor()
            val answers = ArrayDeque(listOf("t1", "t2", "t3"))
            val server = TokenServer(
                configure = {
                    authorizationUrl = AUTHORIZE
                    scopes = setOf("a")
                    grant = visitor.grant
                },
            ) { granted(token = answers.removeFirst(), more = LASTING) }

            server.withTokens { source ->
                source.token() shouldBe Secret("t1")
                source.widen(setOf("b")) shouldBe true
                source.token() shouldBe Secret("t2")
                source.grantedScopes() shouldBe setOf("a", "b")
                source.widen(setOf("c")) shouldBe true
            }

            visitor.scopes shouldBe listOf("a", "a b", "a b c")
        }

        test("stays the one it was when the person refuses") {
            val answers = ArrayDeque(listOf(true, false))
            val visitor = Visitor(isWilling = answers::removeFirst)
            val server = TokenServer(
                configure = {
                    authorizationUrl = AUTHORIZE
                    scopes = setOf("a")
                    grant = visitor.grant
                },
            ) { granted(token = "t1", more = LASTING) }

            server.withTokens { source ->
                source.token()
                source.widen(setOf("b")) shouldBe false
                source.token() shouldBe Secret("t1")
                source.grantedScopes() shouldBe setOf("a")
                source.grant.value shouldBe Grant.RefreshToken(Secret("r1"))
            }
        }

        test("cannot come from a refresh token, nor for something that is no scope") {
            val refreshing = TokenServer(configure = { grant = Grant.RefreshToken(Secret("r0")) }) { granted("t1") }
            val own = TokenServer(configure = { authentication = basic }) { error("invalid_scope") }

            refreshing.withTokens { source -> source.widen(setOf("a")) } shouldBe false
            own.withTokens { source -> listOf(source.widen(setOf("a b")), source.widen(setOf("a"))) } shouldBe
                listOf(false, false)
            refreshing.requests.size shouldBe 0
            own.requests.size shouldBe 1
        }
    }
})
