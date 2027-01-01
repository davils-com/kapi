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

package com.davils.kapi.mcp.client.conformance

import com.davils.kapi.mcp.client.login.LoginSettingsBuilder
import com.davils.kapi.runtime.client.dpop.DpopProofs
import com.davils.kapi.runtime.client.dpop.dpopProofs
import com.davils.kapi.runtime.client.oauth.AuthorizationRequest
import com.davils.kapi.runtime.client.oauth.AuthorizationResponse
import com.davils.kapi.runtime.client.oauth.ClientAuthentication
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.RegisteredClient
import com.davils.kapi.runtime.client.oauth.TokenTypes
import com.davils.kapi.runtime.client.oauth.oauthTokens
import com.davils.kapi.runtime.core.security.Secret
import com.davils.kapi.runtime.core.security.TokenSource
import com.davils.kore.core.outcome.getOrNull
import com.davils.krypt.core.SecretBytes
import com.davils.krypt.core.algorithm.KeyType
import com.davils.krypt.jose.JoseKey
import com.davils.krypt.jose.jws.JwsAlgorithm
import com.davils.krypt.primitive.Crypto
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.hostWithPort
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlin.io.encoding.Base64

private const val REDIRECT: String = "http://127.0.0.1:3000/callback"

private const val DESCRIPTION: String = "https://conformance-test.local/client-metadata.json"

internal class Visitor(private val http: HttpClient, private val assignment: Assignment) {
    suspend fun proofs(): DpopProofs? {
        if (!assignment.scenario.startsWith("auth/dpop")) return null
        val crypto = Crypto()
        val pair = crypto.keys.generate(KeyType.P256)
        return dpopProofs(
            crypto = crypto,
            key = JoseKey.Private(pair.privateKey),
            publicKey = pair.publicKey,
            algorithm = JwsAlgorithm.ES256,
        )
    }

    suspend fun known(): Map<String, RegisteredClient> {
        val authentication = shared() ?: signing() ?: ClientAuthentication.None.takeIf { identity() != null }
        val client = authentication?.let { found -> RegisteredClient(assignment.text("client_id").orEmpty(), found) }
        return client?.let { found -> mapOf((assignment.text("issuer") ?: vouching()) to found) }.orEmpty()
    }

    fun prepare(settings: LoginSettingsBuilder, known: Map<String, RegisteredClient>, proofs: DpopProofs?) {
        settings.grant = grantOf(known.keys.firstOrNull())
        settings.clientMetadataUrl = DESCRIPTION
        settings.dpop = proofs
        known.forEach { [issuer, client] -> settings.client(issuer, client) }
    }

    private fun grantOf(issuer: String?): Grant {
        val isAlone = assignment.scenario.startsWith("auth/client-credentials")
        val vouched = identity() ?: issuer?.let(::provided)
        return vouched?.let(Grant::JwtBearer)
            ?: Grant.ClientCredentials.takeIf { isAlone }
            ?: Grant.AuthorizationCode(REDIRECT, ::visit)
    }

    private fun identity(): TokenSource? = assignment.text("valid_jwt")?.let { text -> TokenSource { Secret(text) } }

    private fun provided(issuer: String): TokenSource? {
        val token = assignment.text("idp_id_token") ?: return null
        return oauthTokens(http) {
            tokenUrl = assignment.text("idp_token_endpoint").orEmpty()
            clientId = assignment.text("idp_client_id").orEmpty()
            authentication = ClientAuthentication.None
            destinations = local
            grant = Grant.TokenExchange(
                subject = { Secret(token) },
                subjectTokenType = TokenTypes.ID_TOKEN,
                audience = issuer,
                resource = assignment.address,
                requestedTokenType = TokenTypes.ID_JAG,
            )
        }
    }

    private suspend fun visit(request: AuthorizationRequest): AuthorizationResponse? =
        http.get(request.url).headers[HttpHeaders.Location]?.let(AuthorizationResponse::fromRedirect)

    private fun shared(): ClientAuthentication? =
        assignment.text("client_secret")?.let { text -> ClientAuthentication.SecretBasic(Secret(text)) }

    private suspend fun signing(): ClientAuthentication? {
        val lines = assignment.text("private_key_pem")?.lines() ?: return null
        val encoded = lines.filterNot { line -> line.startsWith("-----") }.joinToString("")
        val decoded = Crypto().keys.decodePrivate(SecretBytes.adopt(Base64.decode(encoded)))
        val key = decoded.getOrNull()?.let { found -> JoseKey.Private(found) }
        return key?.let { found -> ClientAuthentication.PrivateKeyJwt(found, JwsAlgorithm.ES256) }
    }

    private suspend fun vouching(): String {
        val address = Url(assignment.address)
        val place = "${address.protocol.name}://${address.hostWithPort}"
        val told = http.get("$place/.well-known/oauth-protected-resource${address.encodedPath}")
        val issuers = schemaOf(told.bodyAsText()).getValue("authorization_servers") as JsonArray
        val first = issuers.first() as JsonPrimitive
        return first.content
    }
}
