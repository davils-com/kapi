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

import com.davils.kapi.runtime.client.oauth.fixture.CLIENT
import com.davils.kapi.runtime.client.oauth.fixture.Jwts
import com.davils.kapi.runtime.client.oauth.fixture.TokenServer
import com.davils.kapi.runtime.client.oauth.fixture.Workload
import com.davils.kapi.runtime.client.oauth.fixture.error
import com.davils.kapi.runtime.client.oauth.fixture.granted
import com.davils.kapi.runtime.client.oauth.fixture.json
import com.davils.kapi.runtime.core.security.Secret
import com.davils.kapi.runtime.core.security.TokenSource
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.engine.mock.toByteArray

private const val ASSERTION: String = "assertion"

private const val FIRST: String = "a.b.c"

private const val SECOND: String = "d.e.f"

private const val TOKEN: String = "t1"

private const val PETS: String = "https://pets.example.com/api"

private const val REJECTED: String = "invalid_grant"

private fun serverFor(source: TokenSource, refusal: String = REJECTED, valid: String = FIRST): TokenServer =
    TokenServer(configure = {
        authentication = ClientAuthentication.None
        grant = Grant.JwtBearer(source)
    }) { request ->
        val form = Jwts.fields(request.body.toByteArray().decodeToString())
        granted(TOKEN).takeIf { form[ASSERTION] == valid } ?: error(refusal)
    }

private fun exchanging(answer: String, requested: String = TokenTypes.ID_JAG): TokenServer = TokenServer(configure = {
    authentication = ClientAuthentication.None
    grant = Grant.TokenExchange(
        subject = { Secret("user") },
        subjectTokenType = TokenTypes.ID_TOKEN,
        audience = "https://login.pets.example.com",
        requestedTokenType = requested,
    )
}) { json(answer) }

private fun issued(type: String, issued: String?): String {
    val named = issued?.let { found -> ""","issued_token_type":"$found"""" }.orEmpty()
    return """{"access_token":"$FIRST","token_type":"$type"$named}"""
}

class OAuthAssertionTest : FunSpec({
    test("a JWT somebody else signed is traded for a token of this client") {
        val tokens = TokenServer(configure = {
            authentication = ClientAuthentication.None
            scopes = setOf("pets:read")
            resource = PETS
            grant = Grant.JwtBearer { Secret(FIRST) }
        })

        tokens.withTokens { source -> source.token() } shouldBe Secret(TOKEN)
        Jwts.fields(tokens.forms.single()) shouldBe mapOf(
            "grant_type" to "urn:ietf:params:oauth:grant-type:jwt-bearer",
            ASSERTION to FIRST,
            "scope" to "pets:read",
            "resource" to PETS,
            "client_id" to CLIENT,
        )
    }

    test("the source is asked only for a token that is needed") {
        val workload = Workload(FIRST)
        val tokens = serverFor(workload)

        tokens.withTokens { source -> List(size = 2) { source.token() } } shouldBe List(size = 2) { Secret(TOKEN) }
        workload.asked shouldBe 1
        tokens.requests.size shouldBe 1
    }

    test("without a JWT the server is asked for nothing") {
        listOf(TokenSource { null }, TokenSource { error("vault down") }).forEach { source ->
            val tokens = serverFor(source)

            tokens.withTokens { found -> found.token() } shouldBe null
            tokens.requests.size shouldBe 0
        }
    }

    test("a JWT the server refuses is replaced once") {
        val tokens = serverFor(source = Workload(FIRST) { SECOND }, valid = SECOND)
        val stubborn = serverFor(source = Workload(FIRST) { SECOND }, valid = "none")

        tokens.withTokens { source -> source.token() } shouldBe Secret(TOKEN)
        stubborn.withTokens { source -> source.token() } shouldBe null
        listOf(tokens, stubborn).forEach { server ->
            server.forms.map { form -> Jwts.fields(form)[ASSERTION] } shouldBe listOf(FIRST, SECOND)
        }
    }

    test("a JWT nobody can replace is not sent again") {
        val sources = listOf(
            TokenSource { Secret(FIRST) },
            Workload(FIRST),
            Workload(FIRST) { FIRST },
            Workload(FIRST) { error("vault down") },
        )

        sources.forEach { source ->
            val tokens = serverFor(source = source, valid = SECOND)
            tokens.withTokens { found -> found.token() } shouldBe null
            tokens.requests.size shouldBe 1
        }
    }

    test("a refusal that is not about the JWT leaves it alone") {
        val tokens = serverFor(source = Workload(FIRST) { SECOND }, refusal = "invalid_scope", valid = SECOND)

        tokens.withTokens { source -> source.token() } shouldBe null
        tokens.requests.size shouldBe 1
    }

    test("an identity provider vouches for its user at another server") {
        val provider = exchanging(issued(type = "N_A", issued = TokenTypes.ID_JAG))

        provider.withTokens { assertions ->
            val tokens = serverFor(assertions)
            tokens.withTokens { source -> source.token() } shouldBe Secret(TOKEN)
            Jwts.fields(tokens.forms.single())[ASSERTION] shouldBe FIRST
        }
        Jwts.fields(provider.forms.single())["requested_token_type"] shouldBe TokenTypes.ID_JAG
    }

    test("what is no access token counts only as what was asked for") {
        val access = TokenTypes.ACCESS_TOKEN
        val wrong = listOf(
            exchanging(issued(type = "N_A", issued = null)),
            exchanging(issued(type = "N_A", issued = TokenTypes.JWT)),
            exchanging(issued(type = "mac", issued = TokenTypes.ID_JAG)),
            exchanging(answer = issued(type = "N_A", issued = access), requested = access),
            TokenServer(configure = {
                authentication = ClientAuthentication.SecretBasic(Secret("s"))
            }) { json(issued(type = "N_A", issued = TokenTypes.ID_JAG)) },
        )

        wrong.forEach { tokens -> tokens.withTokens { source -> source.token() } shouldBe null }
    }
})
