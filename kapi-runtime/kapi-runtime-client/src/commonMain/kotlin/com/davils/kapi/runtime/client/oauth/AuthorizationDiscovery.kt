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

import com.davils.kapi.runtime.client.oauth.internal.Documents
import com.davils.kapi.runtime.client.oauth.internal.OAuthHttp
import com.davils.kapi.runtime.client.oauth.internal.Registrar
import com.davils.kapi.runtime.client.oauth.internal.ResourceLookup
import com.davils.kapi.runtime.client.oauth.internal.ServerLookup
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import io.ktor.client.HttpClient
import kotlin.time.Duration

private const val FOLLOWED: String = "is asked by an HttpClient that follows redirects itself, which leaves the " +
    "destinations unchecked; create it with followRedirects = false"

/**
 * Finds out how to sign in at a resource a caller knows nothing about but its address: who issues its tokens
 * (RFC 9728), what that authorization server can do (RFC 8414 and OpenID Connect Discovery) and, where it is allowed,
 * who the caller is there (RFC 7591). Made with [authorizationDiscovery].
 *
 * Every address it asks comes from a foreign server, so each one has to be protected or on this machine, passes
 * [destinations] first and answers with at most 64 KiB. It keeps nothing. Thread-safe.
 *
 * @since 2.3.0
 */
public class AuthorizationDiscovery internal constructor(http: HttpClient, builder: AuthorizationDiscoveryBuilder) :
    Validatable {
    /**
     * Which addresses may be asked.
     *
     * @since 2.3.0
     */
    public val destinations: DestinationPolicy = builder.destinations

    /**
     * How long one answer may take.
     *
     * @since 2.3.0
     */
    public val timeout: Duration = builder.timeout

    private val isFollowingRedirects: Boolean = builder.isFollowingRedirects

    private val transport: OAuthHttp = OAuthHttp(http = http, destinations = destinations, timeout = timeout)

    private val documents: Documents = Documents(transport)

    private val resources: ResourceLookup = ResourceLookup(documents)

    private val servers: ServerLookup = ServerLookup(documents)

    private val registrar: Registrar = Registrar(transport)

    override fun ValidationScope.validate() {
        if (!timeout.isPositive() || timeout.isInfinite()) {
            fail(::timeout, "must be finite and above zero", OAuthViolationCodes.TIME_INVALID)
        }
        if (isFollowingRedirects) fail(::destinations, FOLLOWED, OAuthViolationCodes.REDIRECTS_FOLLOWED)
    }

    /**
     * Finds the metadata of the protected resource behind [url].
     *
     * @param url the address of the resource, as it is called.
     * @param published where the resource says its metadata is, which
     * [AuthenticationChallenge.resourceMetadata] of a refused call names, or `null` to look at the well-known places.
     * @return the metadata, or why there is none.
     * @since 2.3.0
     */
    public suspend fun resource(url: String, published: String? = null): Outcome<ResourceMetadata, DiscoveryFailure> =
        resources.of(url, published)

    /**
     * Finds the metadata of the authorization server [issuer], at every place [Discovery.Any] names.
     *
     * @param issuer the issuer, compared character by character with the one in the document.
     * @return the metadata, or why there is none.
     * @since 2.3.0
     */
    public suspend fun server(issuer: String): Outcome<ServerMetadata, DiscoveryFailure> =
        servers.of(issuer, Discovery.Any)

    /**
     * Registers a client at an authorization server. Every call registers another one, so keep what it returns with
     * the issuer. Prefer a client the server already knows, or an identifier that is the address of a client metadata
     * document where [ServerMetadata.isClientMetadataSupported] says so.
     *
     * @param server the authorization server.
     * @param registration how the client introduces itself.
     * @return the client, or why there is none.
     * @since 2.3.0
     */
    public suspend fun register(
        server: ServerMetadata,
        registration: ClientRegistration,
    ): Outcome<RegisteredClient, DiscoveryFailure> = registrar.register(server, registration)

    /**
     * Shows the limits.
     *
     * @return the discovery as text.
     * @since 2.3.0
     */
    override fun toString(): String = "AuthorizationDiscovery(timeout=$timeout)"
}
