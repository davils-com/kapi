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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kapi.mcp.server.fixture.TOKENS
import com.davils.kapi.mcp.server.fixture.USE
import com.davils.kapi.mcp.server.fixture.bearer
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.profile
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.server.operation.OperationRateLimit
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val URL: String = "https://api.example/mcp"

private const val ISSUER: String = "https://login.example"

private const val FEW: Int = 7

private fun endpointOf(block: EndpointSettingsBuilder.() -> Unit = {}): Endpoint =
    endpoint(catalog = catalogOf(), profile = profile, block = block)

private fun refused(block: EndpointSettingsBuilder.() -> Unit) {
    shouldThrow<ValidationException> { endpointOf(block) }
}

private fun resourceOf(url: String = URL, block: ProtectedResourceBuilder.() -> Unit = {}): ProtectedResource? =
    endpointOf {
        security(bearer(USE))
        resource(url) {
            authorizationServer(ISSUER)
            block()
        }
    }.settings.resource

class EndpointSettingsTest : FunSpec({
    context("an endpoint") {
        test("is open, has sessions and answers at /mcp unless told otherwise") {
            val settings = endpointOf().settings
            settings.path shouldBe "/mcp"
            settings.operation shouldBe "mcp"
            settings.handshakes shouldBe HandshakeMode.Sessions
            settings.security shouldBe emptyList()
            settings.resource shouldBe null
            settings.origins shouldBe emptySet()
            settings.hosts shouldBe null
            settings.rateLimit shouldBe null
            settings.heartbeat shouldBe null
        }

        test("keeps what it was told") {
            val limit = OperationRateLimit(requests = FEW, per = 1.minutes)
            val settings = endpointOf {
                path = "/tools"
                operation = "tools"
                origins = setOf("https://app.example")
                hosts = setOf("api.example")
                rateLimit = limit
                handshakes = HandshakeMode.Stateless
                codecs = Codecs.Default
                heartbeat = 15.seconds
                context = EmptyCoroutineContext
                security(bearer(USE))
                sessions {
                    maxSessions = FEW
                    maxSessionsPerPrincipal = 2
                    maxRequests = FEW
                    maxIdle = 1.minutes
                    maxEvents = FEW
                    maxReplayLength = 0
                    maxListening = Duration.INFINITE
                }
            }.settings
            settings.path shouldBe "/tools"
            settings.operation shouldBe "tools"
            settings.origins shouldBe setOf("https://app.example")
            settings.hosts shouldBe setOf("api.example")
            settings.rateLimit shouldBe limit
            settings.heartbeat shouldBe 15.seconds
            settings.context shouldBe EmptyCoroutineContext
            settings.security
                .single()
                .single()
                .scheme shouldBe TOKENS
            settings.sessions.toString() shouldBe "SessionLimits(maxSessions=7, maxSessionsPerPrincipal=2, " +
                "maxRequests=7, maxIdle=1m, maxEvents=7, maxReplayLength=0, maxListening=Infinity)"
        }

        test("shows its settings") {
            endpointOf().toString() shouldContain """Endpoint(EndpointSettings("/mcp", security=[]"""
        }

        test("needs a path without variables, a name and a pace") {
            listOf("mcp", "/{id}", "/a?b", "/a#b", "/a b").forEach { text -> refused { path = text } }
            refused { operation = "" }
            refused { heartbeat = Duration.ZERO }
        }

        test("has bounds for its sessions") {
            refused { sessions { maxSessions = 0 } }
            refused { sessions { maxSessionsPerPrincipal = SessionLimits.MAX_SESSIONS + 1 } }
            refused { sessions { maxRequests = 0 } }
            refused { sessions { maxRequests = SessionLimits.MAX_REQUESTS + 1 } }
            refused { sessions { maxIdle = Duration.ZERO } }
            refused { sessions { maxIdle = SessionLimits.MAX_IDLE + 1.days } }
            refused { sessions { maxListening = Duration.ZERO } }
            refused { sessions { maxEvents = SessionLimits.MAX_EVENTS + 1 } }
            refused { sessions { maxReplayLength = SessionLimits.MAX_REPLAY_LENGTH + 1 } }
        }
    }

    context("a protected resource") {
        test("names who gives out tokens and where it is described") {
            val resource = resourceOf {
                name = "Notes"
                documentation = "https://notes.example/docs?for=models#top"
                scopes(USE)
            }
            resource?.url shouldBe URL
            resource?.authorizationServers shouldBe listOf(ISSUER)
            resource?.scopes shouldBe setOf(USE)
            resource?.name shouldBe "Notes"
            resource?.documentation shouldBe "https://notes.example/docs?for=models#top"
            resource?.metadataUrl shouldBe "https://api.example/.well-known/oauth-protected-resource/mcp"
            resource?.toString() shouldBe
                """ProtectedResource("https://api.example/mcp", authorizationServers=["https://login.example"])"""
        }

        test("is described at the root when it is one") {
            listOf("https://api.example", "https://api.example/").forEach { url ->
                resourceOf(url)?.metadataUrl shouldBe "https://api.example/.well-known/oauth-protected-resource"
            }
        }

        test("may be on this machine without TLS and nowhere else") {
            listOf("http://localhost:8080/mcp", "http://127.0.0.1", "http://[::1]:1/mcp").forEach { url ->
                resourceOf(url)?.url shouldBe url
            }
            listOf(
                "http://api.example/mcp",
                "http://localhost.example/mcp",
                "https:///mcp",
                "https://user@api.example/mcp",
                "https://api.example/mcp?a",
                "https://api.example/mcp#a",
                "https://api.example/a b",
                "https://api.example/\"",
                "https://api.example/ä",
                "/mcp",
            ).forEach { url -> shouldThrow<ValidationException> { resourceOf(url) } }
        }

        test("needs a server that gives out tokens and an endpoint that asks for them") {
            refused {
                security(bearer(USE))
                resource(URL) { }
            }
            refused { resource(URL) { authorizationServer(ISSUER) } }
            shouldThrow<ValidationException> { resourceOf { authorizationServer("http://login.example") } }
            shouldThrow<ValidationException> { resourceOf { documentation = "docs" } }
        }
    }
})
