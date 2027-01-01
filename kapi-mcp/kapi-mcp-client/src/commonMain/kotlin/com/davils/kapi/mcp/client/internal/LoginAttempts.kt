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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.event.LoginStep
import com.davils.kapi.mcp.client.login.LoginSettings
import com.davils.kapi.mcp.client.login.SavedLogin
import com.davils.kapi.runtime.client.oauth.AuthorizationDiscovery
import com.davils.kapi.runtime.client.oauth.ClientRegistration
import com.davils.kapi.runtime.client.oauth.Discovery
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.OAuthTokens
import com.davils.kapi.runtime.client.oauth.RegisteredClient
import com.davils.kapi.runtime.client.oauth.ResourceMetadata
import com.davils.kapi.runtime.client.oauth.ServerMetadata
import com.davils.kapi.runtime.client.oauth.authorizationDiscovery
import com.davils.kapi.runtime.client.oauth.oauthTokens
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.getOrNull
import com.davils.kore.core.outcome.mapFailure
import io.ktor.client.HttpClient
import kotlin.time.Clock

private const val OFFLINE: String = "offline_access"

internal class LoginAttempts(
    private val http: HttpClient,
    private val settings: ConnectionSettings,
    private val login: LoginSettings,
    private val address: String,
) {
    private val discovery: AuthorizationDiscovery = authorizationDiscovery(http) {
        destinations = login.destinations
        timeout = login.timeout
    }

    private val grant: Grant = checkNotNull(login.grant) { "A login has a grant" }

    fun isOurs(saved: SavedLogin): Boolean = saved.address == address

    fun resumed(saved: SavedLogin): LoginSession? =
        saved.refreshToken?.let { token -> sessionOrNull(saved, Grant.RefreshToken(token)) }

    suspend fun enter(challenge: Challenge, held: Set<String>, known: SavedLogin?): Outcome<LoginSession, LoginStep> {
        val found = discovery.resource(url = address, published = challenge.resourceMetadata)
        val resource = found.mapFailure { LoginStep.Resource }
        return resource.flatMap { metadata -> entered(metadata, Wish(challenge.scopes, held, known)) }
    }

    private suspend fun entered(resource: ResourceMetadata, wish: Wish): Outcome<LoginSession, LoginStep> {
        val chosen = attempted { login.issuerChoice.choose(resource.authorizationServers) }.getOrNull()
        val issuer = chosen?.takeIf { found -> found in resource.authorizationServers }
            ?: return Outcome.Failure(LoginStep.Issuer)
        val server = discovery.server(issuer).mapFailure { LoginStep.Metadata }
        return server.flatMap { found -> granted(resource, found, wish) }
    }

    private suspend fun granted(
        resource: ResourceMetadata,
        server: ServerMetadata,
        wish: Wish,
    ): Outcome<LoginSession, LoginStep> {
        val scopes = scopesOf(resource, server, wish)
        val client = clientOf(server, scopes, wish.known)
        val origin = client?.let { found ->
            originOf(resource = resource, server = server, client = found, scopes = scopes)
        }
        val session = origin?.let { saved -> sessionOrNull(saved, grant) } ?: return Outcome.Failure(LoginStep.Client)
        val isIn = session.tokens.token() != null
        return Outcome.Success(session).takeIf { isIn } ?: Outcome.Failure(LoginStep.Token)
    }

    private fun originOf(
        resource: ResourceMetadata,
        server: ServerMetadata,
        client: RegisteredClient,
        scopes: Set<String>,
    ): SavedLogin = SavedLogin(
        address = address,
        resource = resource.resource,
        issuer = server.issuer,
        client = client,
        refreshToken = null,
        scopes = scopes,
    )

    private fun scopesOf(resource: ResourceMetadata, server: ServerMetadata, wish: Wish): Set<String> {
        val asked = wish.asked.ifEmpty { resource.scopes } + wish.held + login.scopes
        val isLasting = login.isLasting && OFFLINE in server.scopes && isPersonal()
        return asked + listOf(OFFLINE).filter { isLasting }
    }

    private suspend fun clientOf(server: ServerMetadata, scopes: Set<String>, known: SavedLogin?): RegisteredClient? {
        val given = login.clients[server.issuer]
        if (given != null || !isPersonal()) return given
        val kept = known?.takeIf { found -> found.issuer == server.issuer && !isExpired(found.client) }
        val described = login.clientMetadataUrl?.takeIf { server.isClientMetadataSupported }
        return described?.let { url -> RegisteredClient(url) }
            ?: kept?.client
            ?: registered(server, scopes)
    }

    private suspend fun registered(server: ServerMetadata, scopes: Set<String>): RegisteredClient? {
        if (!login.isRegistrationAllowed) return null
        val registration = ClientRegistration(
            name = settings.clientTitle ?: settings.clientName,
            redirectUris = listOfNotNull((grant as? Grant.AuthorizationCode)?.redirectUri),
            isNative = login.isNative,
            scopes = scopes,
        )
        return discovery.register(server, registration).getOrNull()
    }

    private fun sessionOrNull(origin: SavedLogin, grant: Grant): LoginSession? {
        val tokens = isolated { tokensOf(origin, grant) }
        return tokens.getOrNull()?.let { found -> LoginSession(found, origin) }
    }

    private fun isExpired(client: RegisteredClient): Boolean {
        val end = client.expiresAt ?: return false
        return end <= Clock.System.now()
    }

    private fun isPersonal(): Boolean = grant is Grant.AuthorizationCode || grant is Grant.DeviceCode

    private fun tokensOf(origin: SavedLogin, grant: Grant): OAuthTokens = oauthTokens(http) {
        issuer = origin.issuer
        discovery = Discovery.Any
        clientId = origin.client.clientId
        authentication = origin.client.authentication
        this.grant = grant
        scopes = origin.scopes
        resource = origin.resource
        isPkceRequired = true
        destinations = login.destinations
        timeout = login.timeout
        dpop = login.dpop
        crypto = login.crypto
        events = settings.events
        timeSource = settings.timeSource
    }

    private data class Wish(val asked: Set<String>, val held: Set<String>, val known: SavedLogin?)
}
