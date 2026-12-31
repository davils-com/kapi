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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.client.fixture.ADDRESS
import com.davils.kapi.mcp.client.fixture.AUTHORIZATION
import com.davils.kapi.mcp.client.fixture.Authority
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.ISSUER
import com.davils.kapi.mcp.client.fixture.METADATA
import com.davils.kapi.mcp.client.fixture.READ_SCOPE
import com.davils.kapi.mcp.client.fixture.REGISTRATION
import com.davils.kapi.mcp.client.fixture.SERVER
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.TOKENS
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.login.SavedLogin
import com.davils.kapi.runtime.client.dpop.dpopProofs
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.RegisteredClient
import com.davils.krypt.core.algorithm.KeyType
import com.davils.krypt.jose.JoseKey
import com.davils.krypt.jose.jws.JwsAlgorithm
import com.davils.krypt.primitive.Crypto
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

private const val CLIENT_ID: String = "client_id"

private fun savedAt(issuer: String): SavedLogin = SavedLogin(
    address = ADDRESS,
    resource = ADDRESS,
    issuer = issuer,
    client = RegisteredClient(clientId = "c-0", expiresAt = Clock.System.now() + 1.hours),
    refreshToken = null,
)

class LoginEdgeTest : FunSpec({
    test("a client belongs to who registered it") {
        mapOf(ISSUER to "c-0", "https://former.example.com" to "c-1").forEach { [issuer, client] ->
            val authority = Authority()
            authority.saved[SERVER] = savedAt(issuer)
            Site.modern { authority.guard(this) }.connected({
                login {
                    grant = authority.grant
                    store = authority
                }
            }) { connection -> connection.open().value() }
            authority.visits.single()[CLIENT_ID] shouldBe client
        }
    }

    test("without a word about scopes the server is asked which it has") {
        val authority = Authority()
        val site = Site.modern {
            authority.guard(this)
            before { asked ->
                val isOpen = asked.url != ADDRESS || asked.header(AUTHORIZATION) != null
                Served(status = 401).takeUnless { isOpen }
            }
            on(METADATA) {
                val scopes = """"scopes_supported":["$READ_SCOPE"]"""
                Served(body = """{"resource":"$ADDRESS","authorization_servers":["$ISSUER"],$scopes}""")
            }
        }
        site.connected({
            clientTitle = "Probe"
            login {
                grant = authority.grant
                clientMetadataUrl = "https://app.example.com/client.json"
            }
        }) { connection ->
            connection.open().value()
            connection.logOut() shouldBe true
        }
        authority.visits.single()["scope"] shouldBe "$READ_SCOPE offline_access"
        site.asked.single { asked -> asked.url == REGISTRATION }.body shouldContain """"client_name":"Probe""""
    }

    test("a person may confirm on another device") {
        val authority = Authority(more = ""","device_authorization_endpoint":"$ISSUER/device"""")
        val site = Site.modern {
            authority.guard(this)
            on("$ISSUER/device") {
                val codes = """"device_code":"d","user_code":"AB-CD","verification_uri":"$ISSUER/activate""""
                Served(body = """{$codes,"expires_in":60,"interval":1}""")
            }
        }
        val shown = mutableListOf<String>()
        site.connected({
            login { grant = Grant.DeviceCode({ code -> shown += code.userCode }) }
        }) { connection -> connection.call(ECHO).value() }
        shown shouldBe listOf("AB-CD")
        site.asked.last { asked -> asked.url == TOKENS }.form["device_code"] shouldBe "d"
    }

    test("a token may be bound to a key of the client") {
        val crypto = Crypto()
        val pair = crypto.keys.generate(KeyType.P256)
        val proofs = dpopProofs(
            crypto = crypto,
            key = JoseKey.Private(pair.privateKey),
            publicKey = pair.publicKey,
            algorithm = JwsAlgorithm.ES256,
        )
        val authority = Authority()
        val site = Site.modern {
            authority.guard(this)
            before { asked ->
                val isOpen = asked.url != ADDRESS || asked.header(AUTHORIZATION) != null
                authority.challenge().takeUnless { isOpen }
            }
            on(TOKENS) { Served(body = """{"access_token":"t","token_type":"DPoP"}""") }
        }
        site.connected({
            login {
                grant = authority.grant
                dpop = proofs
                this.crypto = crypto
            }
        }) { connection -> connection.call(ECHO).value() }
        val call = site.asked.last()
        call.header(AUTHORIZATION).orEmpty() shouldStartWith "DPoP "
        call.header("DPoP").shouldNotBeNull()
    }
})
