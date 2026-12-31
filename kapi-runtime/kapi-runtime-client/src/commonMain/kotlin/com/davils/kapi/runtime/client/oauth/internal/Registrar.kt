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

import com.davils.kapi.runtime.client.oauth.ClientAuthentication
import com.davils.kapi.runtime.client.oauth.ClientRegistration
import com.davils.kapi.runtime.client.oauth.DiscoveryFailure
import com.davils.kapi.runtime.client.oauth.RegisteredClient
import com.davils.kapi.runtime.client.oauth.ServerMetadata
import com.davils.kapi.runtime.core.security.Secret
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.time.Instant

private const val METHOD: String = "token_endpoint_auth_method"

private const val NONE: String = "none"

private const val DEFAULT_METHOD: String = "client_secret_basic"

private val created: Set<Int> = setOf(200, 201)

private val methods: Map<String, (Secret) -> ClientAuthentication> = mapOf(
    NONE to { _ -> ClientAuthentication.None },
    DEFAULT_METHOD to { secret -> ClientAuthentication.SecretBasic(secret) },
    "client_secret_post" to { secret -> ClientAuthentication.SecretPost(secret) },
)

internal class Registrar(private val transport: OAuthHttp) {
    suspend fun register(
        server: ServerMetadata,
        registration: ClientRegistration,
    ): Outcome<RegisteredClient, DiscoveryFailure> {
        val endpoint = server.registrationEndpoint ?: return Outcome.Failure(DiscoveryFailure.Unregistered)
        return when (val reply = transport.post(endpoint, bodyOf(registration))) {
            is Reply.Answered -> clientOf(reply)
            is Reply.Failed -> Outcome.Failure(Documents.failureOf(reply))
        }
    }

    private fun bodyOf(registration: ClientRegistration): JsonObject = buildJsonObject {
        val optional = listOf(
            "scope" to registration.scopes.joinToString(" ").takeIf(String::isNotEmpty),
            "client_uri" to registration.uri,
            "software_id" to registration.softwareId,
            "software_version" to registration.softwareVersion,
        )
        put("client_name", JsonPrimitive(registration.name))
        put("redirect_uris", arrayOf(registration.redirectUris))
        put("grant_types", arrayOf(listOf("authorization_code", "refresh_token")))
        put("response_types", arrayOf(listOf("code")))
        put("application_type", JsonPrimitive("native".takeIf { registration.isNative } ?: "web"))
        put(METHOD, JsonPrimitive(NONE))
        optional.forEach { [name, value] -> value?.let { text -> put(name, JsonPrimitive(text)) } }
    }

    private fun arrayOf(texts: List<String>): JsonArray = JsonArray(texts.map(::JsonPrimitive))

    private fun clientOf(reply: Reply.Answered): Outcome<RegisteredClient, DiscoveryFailure> {
        if (reply.status !in created) return Outcome.Failure(DiscoveryFailure.Unregistered)
        val client = OAuthJson.objectOf(reply.content)?.let(::readClient)
        return client?.let { found -> Outcome.Success(found) } ?: Outcome.Failure(DiscoveryFailure.Malformed)
    }

    private fun readClient(json: JsonObject): RegisteredClient? {
        val id = OAuthJson.text(json, "client_id")?.takeIf { text ->
            text.isNotBlank() && text.none(Char::isISOControl)
        }
        val authentication = authenticationOf(json)
        if (id == null || authentication == null) return null
        val end = OAuthJson.number(json, "client_secret_expires_at")?.takeIf { seconds -> seconds > 0 }
        return RegisteredClient(
            clientId = id,
            authentication = authentication,
            expiresAt = end?.takeIf { authentication != ClientAuthentication.None }?.let(Instant::fromEpochSeconds),
        )
    }

    private fun authenticationOf(json: JsonObject): ClientAuthentication? {
        val secret = OAuthJson.text(json, "client_secret") ?: return ClientAuthentication.None
        val method = OAuthJson.text(json, METHOD) ?: DEFAULT_METHOD
        return methods[method]?.invoke(Secret(secret))
    }
}
