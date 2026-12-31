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

import com.davils.kapi.runtime.client.oauth.fixture.Authority
import com.davils.kapi.runtime.core.security.Secret
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.getOrNull
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlin.time.Duration
import kotlin.time.Instant

private const val HOST: String = "https://api.example.com"

private const val RESOURCE: String = "$HOST/v1/mcp"

private const val WELL_KNOWN: String = "$HOST/.well-known/oauth-protected-resource"

private const val ISSUER: String = "https://login.example.com/tenant"

private const val INSERTED: String = "https://login.example.com/.well-known/oauth-authorization-server/tenant"

private const val OPENID_INSERTED: String = "https://login.example.com/.well-known/openid-configuration/tenant"

private const val APPENDED: String = "$ISSUER/.well-known/openid-configuration"

private const val REGISTER: String = "$ISSUER/register"

private const val TOKEN: String = "$ISSUER/token"

private const val NAME: String = "Example"

private const val END: Long = 1_800_000_000

private fun resourceJson(resource: String, more: String = ""): String =
    """{"resource":"$resource","authorization_servers":["$ISSUER","http://login.example.com","x"]$more}"""

private fun serverJson(issuer: String = ISSUER, more: String = ""): String =
    """{"issuer":"$issuer","token_endpoint":"$TOKEN"$more}"""

private fun <T> failureOf(outcome: Outcome<T, DiscoveryFailure>): DiscoveryFailure? =
    (outcome as? Outcome.Failure)?.failure

private suspend fun registered(
    answer: String,
    created: HttpStatusCode = HttpStatusCode.Created,
): Outcome<RegisteredClient, DiscoveryFailure> {
    val server = serverJson(more = ""","registration_endpoint":"$REGISTER"""")
    val authority = Authority(documents = mapOf(INSERTED to server, REGISTER to answer), created = created)
    return authority.ask { discovery ->
        val found = checkNotNull(discovery.server(ISSUER).getOrNull())
        discovery.register(found, ClientRegistration(name = NAME, redirectUris = listOf("app:/cb")))
    }
}

class AuthorizationDiscoveryTest : FunSpec({
    context("the metadata of a resource") {
        test("is read where the resource says it is") {
            val more =
                ""","scopes_supported":["a","b"],"resource_name":"$NAME","resource_documentation":"$HOST/docs",""" +
                    """"dpop_bound_access_tokens_required":true"""
            val place = "$HOST/metadata?of=mcp"
            val authority = Authority(mapOf(place to resourceJson(RESOURCE, more)))

            val metadata = checkNotNull(
                authority.ask { discovery -> discovery.resource(url = RESOURCE, published = place) }.getOrNull(),
            )

            metadata.resource shouldBe RESOURCE
            metadata.authorizationServers shouldBe listOf(ISSUER)
            metadata.scopes shouldBe setOf("a", "b")
            metadata.name shouldBe NAME
            metadata.documentation shouldBe "$HOST/docs"
            metadata.isDpopRequired shouldBe true
            authority.urls shouldBe listOf(place)
        }

        test("is looked for below the path of the resource first and at the root after that") {
            val authority = Authority(mapOf(WELL_KNOWN to resourceJson(HOST)))

            val found = authority.ask { discovery -> discovery.resource("$RESOURCE?tenant=1") }

            found.getOrNull()?.resource shouldBe HOST
            authority.urls shouldBe listOf("$WELL_KNOWN/v1/mcp", WELL_KNOWN)
        }

        test("may name an address above the one asked for") {
            listOf(RESOURCE, "$RESOURCE/", "$HOST/v1", "$HOST/", "https://API.example.com:443/v1").forEach { resource ->
                val authority = Authority(mapOf(WELL_KNOWN to resourceJson(resource)))

                authority.ask { discovery -> discovery.resource(RESOURCE) }.getOrNull()?.resource shouldBe resource
            }
        }

        test("does not count when it speaks of another resource") {
            val others = listOf(
                "$RESOURCE/admin",
                "$HOST/v",
                "$HOST/v2",
                "$RESOURCE?tenant=2",
                "$HOST:8443/v1/mcp",
                "http://api.example.com/v1/mcp",
                "https://other.example.com/v1/mcp",
                "$RESOURCE#part",
                "%",
            )

            others.forEach { resource ->
                val authority = Authority(mapOf(WELL_KNOWN to resourceJson(resource)))

                failureOf(authority.ask { discovery -> discovery.resource(RESOURCE) }) shouldBe
                    DiscoveryFailure.Mismatched
            }
        }

        test("is missing, malformed or refused, and says which") {
            val authority = Authority(mapOf("$HOST/a" to "<html>", "$HOST/b" to "{}"))

            authority.ask { discovery ->
                failureOf(discovery.resource(RESOURCE)) shouldBe DiscoveryFailure.Missing
                failureOf(discovery.resource(url = RESOURCE, published = "$HOST/a")) shouldBe DiscoveryFailure.Malformed
                failureOf(discovery.resource(url = RESOURCE, published = "$HOST/b")) shouldBe DiscoveryFailure.Malformed
                failureOf(discovery.resource(url = RESOURCE, published = "http://api.example.com/m")) shouldBe
                    DiscoveryFailure.Refused
                failureOf(discovery.resource(url = RESOURCE, published = "https://169.254.169.254/m")) shouldBe
                    DiscoveryFailure.Refused
            }
        }
    }

    context("the metadata of an authorization server") {
        test("is looked for at every place, in the order of the protocol") {
            val more = ""","registration_endpoint":"$REGISTER","scopes_supported":["a"],""" +
                """"client_id_metadata_document_supported":true"""
            val authority = Authority(mapOf(APPENDED to serverJson(more = more)))

            val metadata = checkNotNull(authority.ask { discovery -> discovery.server(ISSUER) }.getOrNull())

            authority.urls shouldBe listOf(INSERTED, OPENID_INSERTED, APPENDED)
            metadata.registrationEndpoint shouldBe REGISTER
            metadata.scopes shouldBe setOf("a")
            metadata.isClientMetadataSupported shouldBe true
        }

        test("of an issuer without a path has two places") {
            val authority = Authority(emptyMap())

            failureOf(authority.ask { discovery -> discovery.server("https://login.example.com") }) shouldBe
                DiscoveryFailure.Missing
            authority.urls.size shouldBe 2
        }

        test("goes on after a page that is no metadata, and never takes that of another issuer") {
            val other = "https://login.example.com"
            val authority = Authority(mapOf(INSERTED to "<html>", OPENID_INSERTED to serverJson(other)))

            failureOf(authority.ask { discovery -> discovery.server(ISSUER) }) shouldBe DiscoveryFailure.Mismatched
        }

        test("does not count with an endpoint that is not protected") {
            val more = ""","registration_endpoint":"http://login.example.com/register""""
            val authority = Authority(mapOf(INSERTED to serverJson(more = more)))

            failureOf(authority.ask { discovery -> discovery.server(ISSUER) }) shouldBe DiscoveryFailure.Malformed
        }

        test("cannot be reached") {
            HttpClient(MockEngine { error("down") }) { followRedirects = false }.use { http ->
                failureOf(authorizationDiscovery(http).server(ISSUER)) shouldBe DiscoveryFailure.Unreachable
            }
        }
    }

    context("a registration") {
        test("introduces a public client") {
            val server = serverJson(more = ""","registration_endpoint":"$REGISTER"""")
            val authority = Authority(mapOf(INSERTED to server, REGISTER to """{"client_id":"c1"}"""))
            val registration = ClientRegistration(
                name = NAME,
                redirectUris = listOf("http://127.0.0.1/cb"),
                isNative = false,
                scopes = setOf("a", "b"),
                uri = HOST,
                softwareId = "s1",
                softwareVersion = "1.0",
            )

            val client = authority.ask { discovery ->
                discovery.register(checkNotNull(discovery.server(ISSUER).getOrNull()), registration)
            }

            client shouldBe Outcome.Success(RegisteredClient("c1"))
            authority.bodies.last() shouldBe """{"client_name":"$NAME","redirect_uris":["http://127.0.0.1/cb"],""" +
                """"grant_types":["authorization_code","refresh_token"],"response_types":["code"],""" +
                """"application_type":"web","token_endpoint_auth_method":"none","scope":"a b","client_uri":"$HOST",""" +
                """"software_id":"s1","software_version":"1.0"}"""
        }

        test("may give the client a secret that ends") {
            val basic = ClientAuthentication.SecretBasic(Secret("s"))
            val post = ClientAuthentication.SecretPost(Secret("s"))
            val end = ""","client_secret_expires_at":"""
            val secret = """{"client_id":"c1","client_secret":"s""""
            val named = { method: String -> """$secret,"token_endpoint_auth_method":"$method"}""" }

            registered("$secret$end$END}").getOrNull() shouldBe
                RegisteredClient("c1", basic, Instant.fromEpochSeconds(END))
            registered("$secret${end}0}").getOrNull() shouldBe RegisteredClient("c1", basic)
            registered(named("client_secret_post")).getOrNull() shouldBe RegisteredClient("c1", post)
            registered(named("none")).getOrNull() shouldBe RegisteredClient("c1")
            failureOf(registered(named("private_key_jwt"))) shouldBe DiscoveryFailure.Malformed
        }

        test("is refused, answered with nonsense or not offered, and says which") {
            failureOf(registered("{}", HttpStatusCode.BadRequest)) shouldBe DiscoveryFailure.Unregistered
            listOf("[]", "{}", """{"client_id":" "}""", """{"client_id":"a\nb"}""").forEach { answer ->
                failureOf(registered(answer)) shouldBe DiscoveryFailure.Malformed
            }
            val authority = Authority(mapOf(INSERTED to serverJson()))
            val outcome = authority.ask { discovery ->
                val server = checkNotNull(discovery.server(ISSUER).getOrNull())
                discovery.register(server, ClientRegistration(name = NAME, redirectUris = emptyList()))
            }
            failureOf(outcome) shouldBe DiscoveryFailure.Unregistered
        }

        test("cannot be reached") {
            val metadata = ServerMetadata(
                issuer = ISSUER,
                tokenEndpoint = TOKEN,
                authorizationEndpoint = null,
                deviceAuthorizationEndpoint = null,
                revocationEndpoint = null,
                codeChallengeMethods = emptyList(),
                registrationEndpoint = REGISTER,
            )
            HttpClient(MockEngine { error("down") }) { followRedirects = false }.use { http ->
                val registration = ClientRegistration(name = NAME, redirectUris = emptyList())
                failureOf(authorizationDiscovery(http).register(metadata, registration)) shouldBe
                    DiscoveryFailure.Unreachable
            }
        }

        test("shows no secret and compares by its fields") {
            val client = RegisteredClient("c1", ClientAuthentication.SecretBasic(Secret("hidden")))

            client.toString() shouldContain "c1"
            client.toString() shouldNotContain "hidden"
            client.hashCode() shouldBe RegisteredClient("c1", client.authentication).hashCode()
            (client == RegisteredClient("c1")) shouldBe false
            client.equals("c1") shouldBe false
        }
    }

    context("a discovery") {
        test("needs a time limit and a client that follows no redirect") {
            HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) }).use { http ->
                shouldThrow<ValidationException> { authorizationDiscovery(http) }
            }
            HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) }) { followRedirects = false }.use { http ->
                listOf(Duration.ZERO, Duration.INFINITE).forEach { limit ->
                    shouldThrow<ValidationException> { authorizationDiscovery(http) { timeout = limit } }
                }
                authorizationDiscovery(http).toString() shouldContain "timeout"
            }
        }
    }

    test("what was found shows only what identifies it") {
        val authority = Authority(mapOf(WELL_KNOWN to resourceJson(HOST)))

        val metadata = checkNotNull(authority.ask { discovery -> discovery.resource(RESOURCE) }.getOrNull())

        metadata.toString() shouldBe "ResourceMetadata($HOST)"
        ClientRegistration(name = NAME, redirectUris = emptyList()).toString() shouldBe "ClientRegistration($NAME)"
    }
})
