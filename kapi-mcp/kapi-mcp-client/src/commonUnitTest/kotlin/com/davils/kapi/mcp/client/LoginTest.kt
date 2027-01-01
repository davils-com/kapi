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
import com.davils.kapi.mcp.client.fixture.CALL
import com.davils.kapi.mcp.client.fixture.DONE
import com.davils.kapi.mcp.client.fixture.ECHO
import com.davils.kapi.mcp.client.fixture.ISSUER
import com.davils.kapi.mcp.client.fixture.LIST
import com.davils.kapi.mcp.client.fixture.METADATA
import com.davils.kapi.mcp.client.fixture.READ_SCOPE
import com.davils.kapi.mcp.client.fixture.REGISTRATION
import com.davils.kapi.mcp.client.fixture.REVOCATION
import com.davils.kapi.mcp.client.fixture.Routes
import com.davils.kapi.mcp.client.fixture.SERVER
import com.davils.kapi.mcp.client.fixture.SERVER_METADATA
import com.davils.kapi.mcp.client.fixture.Served
import com.davils.kapi.mcp.client.fixture.Site
import com.davils.kapi.mcp.client.fixture.TOKENS
import com.davils.kapi.mcp.client.fixture.eventsOf
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.toolNames
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.login.LoginSettingsBuilder
import com.davils.kapi.mcp.client.login.LoginStore
import com.davils.kapi.mcp.client.login.SavedLogin
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.runtime.client.oauth.ClientAuthentication
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.RegisteredClient
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Instant

private const val WRITE_SCOPE: String = "notes:write"

private const val INSUFFICIENT: String = "insufficient_scope"

private const val SCOPE: String = "scope"

private const val CLIENT_ID: String = "client_id"

private const val RENEWAL: String = "refresh_token"

private const val RESOURCE: String = "resource"

private const val SERVICE: String = "service"

private const val WORKLOAD: String = "workload"

private const val LISTS: Int = 3

private const val DOCUMENT: String = "https://app.example.com/client.json"

private const val OPENED: String = "Opened(notes, 2026-07-28)"

private fun siteOf(authority: Authority, configure: Routes.() -> Unit = {}): Site = Site.modern {
    authority.guard(this)
    configure()
}

private fun savedLogin(client: RegisteredClient = RegisteredClient("c-0"), address: String = ADDRESS): SavedLogin =
    SavedLogin(
        address = address,
        resource = ADDRESS,
        issuer = ISSUER,
        client = client,
        refreshToken = Secret("r0"),
        scopes = setOf(READ_SCOPE),
    )

private fun ConnectionSettingsBuilder.asking(authority: Authority, more: LoginSettingsBuilder.() -> Unit = {}) {
    clientName = "probe"
    login {
        grant = authority.grant
        store = authority
        more()
    }
}

class LoginTest : FunSpec({
    test("a server that wants a login gets one") {
        val authority = Authority()
        val site = siteOf(authority)
        val events = eventsOf(count = 2) { bus ->
            site.connected({
                asking(authority)
                events = bus
            }) { connection -> connection.toolNames() shouldBe listOf(ECHO) }
        }
        events shouldBe listOf("LoggedIn(notes, $ISSUER)", OPENED)
        val visit = authority.visits.single()
        visit[SCOPE] shouldBe "$READ_SCOPE offline_access"
        visit[RESOURCE] shouldBe ADDRESS
        visit["code_challenge_method"] shouldBe "S256"
        visit[CLIENT_ID] shouldBe "c-1"
        val registration = site.asked.single { asked -> asked.url == REGISTRATION }
        registration.body shouldContain """"client_name":"probe""""
        registration.body shouldContain "app:/cb"
        val form = site.asked.single { asked -> asked.url == TOKENS }.form
        form[RESOURCE] shouldBe ADDRESS
        site.last(LIST).header(AUTHORIZATION) shouldBe "Bearer t1"
        authority.saved[SERVER]?.refreshToken shouldBe Secret("r1")
    }

    test("a saved login is used without asking anybody") {
        val authority = Authority()
        authority.saved[SERVER] = savedLogin()
        val site = siteOf(authority)
        site.connected({ asking(authority) }) { connection -> connection.toolNames() shouldBe listOf(ECHO) }
        authority.visits.shouldBeEmpty()
        val form = site.asked.single { asked -> asked.url == TOKENS }.form
        listOf("grant_type", RENEWAL, CLIENT_ID).map(form::get) shouldBe listOf(RENEWAL, "r0", "c-0")
        authority.saved[SERVER]?.refreshToken shouldBe Secret("r1")
    }

    test("a saved login of another address is not used") {
        val authority = Authority()
        authority.saved[SERVER] = savedLogin(address = "https://mcp.example.com/other")
        siteOf(authority).connected({ asking(authority) }) { connection -> connection.open().value() }
        authority.visits.size shouldBe 1
    }

    test("a saved login that is not good any more leads to a new one with the same client") {
        val authority = Authority()
        authority.saved[SERVER] = savedLogin()
        val site = Site.modern {
            authority.guard(this)
            on(TOKENS) { asked ->
                val refused = Served(status = 400, body = """{"error":"invalid_grant"}""")
                authority.accepted += "t"
                refused.takeIf { asked.form[RENEWAL] == "r0" }
                    ?: Served(body = """{"access_token":"t","token_type":"Bearer"}""")
            }
        }
        site.connected({ asking(authority) }) { connection -> connection.open().value() }
        authority.visits.single()[CLIENT_ID] shouldBe "c-0"
        site.asked.map { asked -> asked.url } shouldNotContain REGISTRATION
    }

    test("a client whose registration ended registers again") {
        val authority = Authority()
        val client = RegisteredClient(clientId = "c-0", expiresAt = Instant.fromEpochSeconds(1))
        val login = savedLogin(client)
        authority.saved[SERVER] = SavedLogin(
            address = login.address,
            resource = login.resource,
            issuer = login.issuer,
            client = login.client,
            refreshToken = null,
        )
        siteOf(authority).connected({ asking(authority) }) { connection -> connection.open().value() }
        authority.visits.single()[CLIENT_ID] shouldBe "c-1"
    }

    test("a token that ran out is renewed, and logs in again without a refresh token") {
        listOf(true to 1, false to 2).forEach { [isLasting, visits] ->
            val authority = Authority(isLasting = isLasting)
            siteOf(authority).connected({ asking(authority) }) { connection ->
                connection.call(ECHO).value()
                authority.accepted.clear()
                connection.call(ECHO).value() shouldBe ToolResult.text("done")
            }
            authority.visits.size shouldBe visits
        }
    }

    test("a scope that is missing is asked for on top of the others") {
        val authority = Authority()
        val refusal = authority.challenge(status = 403, error = INSUFFICIENT, scope = WRITE_SCOPE)
        val site = siteOf(authority) {
            on(CALL) { asked -> refusal.takeIf { isFirst(asked) } ?: asked.result(DONE) }
        }
        site.connected({ asking(authority) }) { connection ->
            connection.call(ECHO).value() shouldBe ToolResult.text("done")
        }
        val scopes = authority.visits.last().getValue(SCOPE)
        scopes.split(' ').toSet() shouldBe setOf(READ_SCOPE, WRITE_SCOPE, "offline_access")
    }

    test("a scope nobody gets is asked for a few times only") {
        val authority = Authority()
        val refusal = authority.challenge(status = 403, error = INSUFFICIENT, scope = WRITE_SCOPE)
        val site = siteOf(authority) { on(CALL) { refusal } }
        site.connected({ asking(authority) { maxAttempts = 1 } }) { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.Forbidden(setOf(WRITE_SCOPE))
        }
        authority.visits.size shouldBe 2
    }

    test("a refusal that has nothing to do with scopes is final") {
        val authority = Authority()
        val refusal = authority.challenge(status = 403, error = "access_denied")
        val site = siteOf(authority) { on(CALL) { refusal } }
        site.connected({ asking(authority) }) { connection ->
            connection.call(ECHO).failure() shouldBe RemoteFailure.Forbidden(setOf(READ_SCOPE))
        }
        authority.visits.size shouldBe 1
    }

    test("without a way to log in the application learns what is needed") {
        val authority = Authority()
        siteOf(authority).connected { connection ->
            connection.open().failure() shouldBe RemoteFailure.LoginRequired(setOf(READ_SCOPE))
            connection.logOut() shouldBe false
        }
        Site.modern { before { Served(status = 401) } }.connected { connection ->
            connection.open().failure() shouldBe RemoteFailure.LoginRequired()
        }
    }

    test("a login that fails says at which step") {
        val steps = listOf<Pair<String, (Routes) -> Unit>>(
            "Resource" to { routes -> routes.on(METADATA) { Served.MISSING } },
            "Issuer" to { routes ->
                routes.on(METADATA) { Served(body = """{"resource":"$ADDRESS","authorization_servers":[]}""") }
            },
            "Metadata" to { routes -> routes.on(SERVER_METADATA) { Served.MISSING } },
            "Client" to { routes -> routes.on(REGISTRATION) { Served(status = 403) } },
            "Token" to { routes -> routes.on(TOKENS) { Served(status = 400, body = """{"error":"invalid_grant"}""") } },
        )
        steps.forEach { [step, spoil] ->
            val authority = Authority()
            val site = siteOf(authority) { spoil(this) }
            val events = eventsOf(count = 2) { bus ->
                site.connected({
                    asking(authority)
                    events = bus
                }) { connection ->
                    connection.open().failure() shouldBe RemoteFailure.LoginRequired(setOf(READ_SCOPE))
                }
            }
            events shouldContain "LoginFailed(notes, $step)"
        }
    }

    test("the application decides who issues the token") {
        val choices = listOf<suspend (List<String>) -> String?>(
            { null },
            { "https://other.example.com" },
            { error("broken") },
        )
        choices.forEach { choice ->
            val authority = Authority()
            val site = siteOf(authority)
            site.connected({
                asking(authority) { issuerChoice = { issuers -> choice(issuers) } }
            }) { connection ->
                connection.open().failure() shouldBe RemoteFailure.LoginRequired(setOf(READ_SCOPE))
            }
            authority.visits.shouldBeEmpty()
        }
    }

    test("a client the application has comes before every other") {
        val authority = Authority(more = ""","client_id_metadata_document_supported":true""")
        val known = RegisteredClient(clientId = "mine", authentication = ClientAuthentication.None)
        siteOf(authority).connected({
            asking(authority) {
                client(ISSUER, known)
                clientMetadataUrl = DOCUMENT
            }
        }) { connection -> connection.open().value() }
        siteOf(authority).connected({
            asking(authority) {
                store = null
                clientMetadataUrl = DOCUMENT
                isLasting = false
            }
        }) { connection -> connection.open().value() }
        authority.visits.map { visit -> visit[CLIENT_ID] } shouldBe listOf("mine", DOCUMENT)
        authority.visits.last()[SCOPE] shouldBe READ_SCOPE
    }

    test("a login lasts only where the server knows how") {
        val authority = Authority(scopes = """"$READ_SCOPE"""")
        siteOf(authority).connected({ asking(authority) }) { connection -> connection.open().value() }
        authority.visits.single()[SCOPE] shouldBe READ_SCOPE
    }

    test("a client that may not register does not") {
        val authority = Authority()
        val site = siteOf(authority)
        site.connected({ asking(authority) { isRegistrationAllowed = false } }) { connection ->
            connection.open().failure() shouldBe RemoteFailure.LoginRequired(setOf(READ_SCOPE))
        }
        site.asked.map { asked -> asked.url } shouldNotContain REGISTRATION
    }

    test("a program logs in without a person") {
        val authority = Authority(isLasting = false)
        val site = siteOf(authority)
        site.connected({
            login {
                grant = Grant.ClientCredentials
                scopes = setOf(WRITE_SCOPE)
                client(ISSUER, RegisteredClient(SERVICE, ClientAuthentication.SecretBasic(Secret("k"))))
            }
        }) { connection ->
            connection.call(ECHO).value()
            authority.accepted.clear()
            connection.call(ECHO).value()
        }
        val forms = site.asked.filter { asked -> asked.url == TOKENS }.map { asked -> asked.form }
        forms.map { form -> form["grant_type"] }.toSet() shouldBe setOf("client_credentials")
        forms.first()[SCOPE] shouldBe "$READ_SCOPE $WRITE_SCOPE"
    }

    test("a workload logs in with the identity its platform gave it") {
        val authority = Authority(isLasting = false)
        val site = siteOf(authority)
        site.connected({
            login {
                grant = Grant.JwtBearer { Secret(WORKLOAD) }
                client(ISSUER, RegisteredClient(SERVICE))
            }
        }) { connection -> connection.call(ECHO).value() }
        val form = site.asked.single { asked -> asked.url == TOKENS }.form
        form["assertion"] shouldBe WORKLOAD
        form[RESOURCE] shouldBe ADDRESS
    }

    test("what others could use goes only to an issuer the application named") {
        val grants = listOf(
            Grant.JwtBearer { Secret(WORKLOAD) },
            Grant.TokenExchange(subject = { Secret("user") }),
            Grant.RefreshToken(Secret("kept")),
        )
        grants.forEach { chosen ->
            val authority = Authority(more = ""","client_id_metadata_document_supported":true""")
            val site = siteOf(authority)
            site.connected({
                login {
                    grant = chosen
                    clientMetadataUrl = DOCUMENT
                    client("https://ours.example.com", RegisteredClient(SERVICE))
                }
            }) { connection ->
                connection.open().failure() shouldBe RemoteFailure.LoginRequired(setOf(READ_SCOPE))
            }
            site.asked.map { asked -> asked.url } shouldNotContain TOKENS
        }
    }

    test("a program needs a client of its own that can prove itself") {
        val clients = listOf<LoginSettingsBuilder.() -> Unit>({}, { client(ISSUER, RegisteredClient(SERVICE)) })
        clients.forEach { configure ->
            val authority = Authority()
            val site = siteOf(authority)
            site.connected({
                login {
                    grant = Grant.ClientCredentials
                    configure()
                }
            }) { connection ->
                connection.open().failure() shouldBe RemoteFailure.LoginRequired(setOf(READ_SCOPE))
            }
            site.asked.map { asked -> asked.url } shouldNotContain REGISTRATION
        }
    }

    test("who logs out is forgotten, everywhere") {
        val authority = Authority()
        val site = siteOf(authority)
        site.connected({ asking(authority) }) { connection ->
            connection.logOut() shouldBe false
            connection.toolNames() shouldBe listOf(ECHO)
            connection.logOut() shouldBe true
            authority.saved.keys.shouldBeEmpty()
            site.asked.map { asked -> asked.url } shouldContain REVOCATION
            authority.accepted.clear()
            connection.toolNames() shouldBe listOf(ECHO)
            connection.logOut() shouldBe true
        }
        authority.visits.size shouldBe 2
        site.count(LIST) shouldBe LISTS
    }

    test("a store that fails does not keep anybody from logging in") {
        val authority = Authority()
        val broken = object : LoginStore {
            override suspend fun load(server: String): SavedLogin? = error("load")

            override suspend fun save(server: String, login: SavedLogin): Unit = error("save")

            override suspend fun forget(server: String): Unit = error("forget")
        }
        val events = eventsOf(count = 2) { bus ->
            siteOf(authority).connected({
                asking(authority) { store = broken }
                events = bus
            }) { connection -> connection.open().value() }
        }
        events.toSet() shouldBe setOf("StoreFailed(notes, Logins, IllegalStateException)")
    }
})
