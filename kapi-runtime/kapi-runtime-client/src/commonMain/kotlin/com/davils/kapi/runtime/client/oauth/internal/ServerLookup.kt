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

package com.davils.kapi.runtime.client.oauth.internal

import com.davils.kapi.runtime.client.internal.Texts
import com.davils.kapi.runtime.client.oauth.Discovery
import com.davils.kapi.runtime.client.oauth.DiscoveryFailure
import com.davils.kapi.runtime.client.oauth.ServerMetadata
import com.davils.kore.core.outcome.Outcome

internal class ServerLookup(private val documents: Documents) {
    suspend fun of(issuer: String, discovery: Discovery): Outcome<ServerMetadata, DiscoveryFailure> =
        documents.firstOf(WellKnown.serverPlaces(issuer, discovery)) { text -> read(text, issuer) }

    private fun read(text: String, issuer: String): Outcome<ServerMetadata, DiscoveryFailure> {
        val metadata = MetadataResponse.of(text)?.let(::metadataOf)
        val failure = DiscoveryFailure.Mismatched.takeIf { metadata != null } ?: DiscoveryFailure.Malformed
        val matching = metadata?.takeIf { found -> found.issuer == issuer }
        return matching?.let { found -> Outcome.Success(found) } ?: Outcome.Failure(failure)
    }

    private fun metadataOf(response: MetadataResponse): ServerMetadata? {
        val token = response.tokenEndpoint
        val optional = listOfNotNull(
            response.authorizationEndpoint,
            response.deviceAuthorizationEndpoint,
            response.revocationEndpoint,
            response.registrationEndpoint,
        )
        val isProtected = optional.all(Texts::isProtectedUrl)
        val endpoint = token?.takeIf { url -> isProtected && Texts.isProtectedUrl(url) } ?: return null
        return ServerMetadata(
            issuer = response.issuer,
            tokenEndpoint = endpoint,
            authorizationEndpoint = response.authorizationEndpoint,
            deviceAuthorizationEndpoint = response.deviceAuthorizationEndpoint,
            revocationEndpoint = response.revocationEndpoint,
            codeChallengeMethods = response.codeChallengeMethods,
            isIssuerReturned = response.isIssuerReturned,
            registrationEndpoint = response.registrationEndpoint,
            scopes = response.scopes.toSet(),
            isClientMetadataSupported = response.isClientMetadataSupported,
        )
    }
}
