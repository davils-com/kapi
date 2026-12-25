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
import com.davils.kapi.runtime.client.oauth.fixture.Person
import com.davils.kapi.runtime.client.oauth.fixture.TokenServer
import com.davils.kapi.runtime.client.oauth.fixture.granted
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val ALICE: String = "alice"

private const val BOB: String = "bob"

private const val ALICES: String = "t-$ALICE"

private const val BOBS: String = "t-$BOB"

private const val REVOKE: String = "https://login.example.com/revoke"

private const val THREE: Int = 3

private const val FOUR: Int = 4

private const val EXCHANGE: String = "urn:ietf:params:oauth:grant-type:token-exchange"

private const val LIFETIME: String = ""","expires_in":3600"""

private val basic: ClientAuthentication = ClientAuthentication.SecretBasic(Secret("s"))

private suspend fun fieldsOf(request: HttpRequestData): Map<String, String> =
    Jwts.fields(request.body.toByteArray().decodeToString())

private fun exchanging(
    isRefreshed: Boolean = false,
    grant: Grant.TokenExchange = Grant.TokenExchange(subject = { Person.current() }),
    configure: OAuthSettingsBuilder.() -> Unit = {},
): TokenServer = TokenServer(
    configure = {
        authentication = basic
        revocationUrl = REVOKE
        this.grant = grant
        configure()
    },
) { request ->
    val fields = fieldsOf(request)
    val names = listOfNotNull(fields["subject_token"] ?: fields["refresh_token"], fields["actor_token"])
    val name = names.joinToString("+").removePrefix("r-")
    val refresh = ""","refresh_token":"r-$name"""".takeIf { isRefreshed }.orEmpty()
    granted("t-$name", more = LIFETIME + refresh)
}

private suspend fun OAuthTokens.tokenOf(name: String?): String? = withContext(Person(name)) { token()?.reveal() }

class OAuthExchangeTest : FunSpec({
    context("a token exchange for several people") {
        listOf(false, true).forEach { isRefreshed ->
            test("hands everybody their own token, with a refresh token: $isRefreshed") {
                val clock = TestTimeSource()
                val tokens = exchanging(isRefreshed) { timeSource = clock }

                tokens.withTokens { source ->
                    listOf(ALICE, BOB, null, ALICE).map { name -> source.tokenOf(name) } shouldBe
                        listOf(ALICES, BOBS, null, ALICES)
                    tokens.requests.size shouldBe 2
                    clock += 120.minutes
                    listOf(BOB, ALICE, null).map { name -> source.tokenOf(name) } shouldBe
                        listOf(BOBS, ALICES, null)
                    source.grant.value.name shouldBe EXCHANGE
                }

                tokens.requests.size shouldBe FOUR
            }
        }

        test("hands everybody their own token when they call at the same time").config(timeout = 20.seconds) {
            val people = listOf(ALICE, BOB, null)
            val names = people + people + people
            val tokens = exchanging(isRefreshed = true)

            val found = tokens.withTokens { source ->
                coroutineScope { names.map { name -> async { source.tokenOf(name) } }.awaitAll() }
            }

            found shouldBe names.map { name -> name?.let { known -> "t-$known" } }
            tokens.requests.size shouldBe 2
        }

        test("tells the actors apart") {
            val exchange = Grant.TokenExchange(subject = { Secret(ALICE) }, actor = { Person.current() })
            val tokens = exchanging(grant = exchange)

            tokens.withTokens { source -> listOf("a", "b", null).map { name -> source.tokenOf(name) } } shouldBe
                listOf("t-alice+a", "t-alice+b", null)
        }

        test("replaces the rejected token of the person who calls, and no other") {
            val tokens = exchanging()

            tokens.withTokens { source ->
                val rejected = source.tokenOf(ALICE)?.let(::Secret)
                source.tokenOf(BOB)
                withContext(Person(ALICE)) { source.refresh(rejected) } shouldBe false
                withContext(Person(null)) { source.refresh(rejected) } shouldBe false
                source.tokenOf(BOB)
            }

            tokens.forms.map { form -> Jwts.fields(form)["subject_token"] } shouldBe listOf(ALICE, BOB, ALICE)
        }

        test("revokes the token of the person who calls, and no other") {
            val tokens = exchanging(isRefreshed = true)

            tokens.withTokens { source ->
                source.tokenOf(ALICE)
                source.tokenOf(BOB)
                withContext(Person(ALICE)) { source.revoke() } shouldBe Revocation.Revoked
                withContext(Person(null)) { source.revoke() } shouldBe Revocation.NothingHeld
                source.tokenOf(BOB)
            }

            tokens.requests.size shouldBe THREE
            Jwts.fields(tokens.forms.last())["token"] shouldBe "r-alice"
        }

        test("holds the tokens of the people who called last") {
            val tokens = exchanging { maxSubjects = 1 }

            tokens.withTokens { source ->
                listOf(ALICE, ALICE, BOB, ALICE).map { name -> source.tokenOf(name) }
            } shouldBe listOf(ALICES, ALICES, BOBS, ALICES)

            tokens.requests.size shouldBe THREE
        }
    }
})
