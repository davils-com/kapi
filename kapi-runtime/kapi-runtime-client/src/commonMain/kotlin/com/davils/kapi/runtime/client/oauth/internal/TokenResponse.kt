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

import com.davils.kapi.runtime.core.security.Secret
import kotlinx.serialization.json.JsonObject

internal class TokenResponse(
    val accessToken: String,
    val tokenType: String,
    val expiresIn: Long?,
    val refreshToken: Secret?,
    val scopes: Set<String>?,
    val issuedTokenType: String?,
) {
    companion object {
        fun of(text: String): TokenResponse? {
            val json = OAuthJson.objectOf(text)
            return json?.let(::of)
        }

        private fun of(json: JsonObject): TokenResponse? {
            val token = OAuthJson.text(json, "access_token")
            val type = OAuthJson.text(json, "token_type")
            val refresh = OAuthJson.text(json, "refresh_token")?.takeIf(String::isNotEmpty)
            if (refresh == null && (token == null || type == null)) return null
            return TokenResponse(
                accessToken = token.orEmpty(),
                tokenType = type.orEmpty(),
                expiresIn = OAuthJson.lifetime(json, "expires_in"),
                refreshToken = refresh?.let(::Secret),
                scopes = OAuthJson.text(json, "scope")?.let(::scopesOf),
                issuedTokenType = OAuthJson.text(json, "issued_token_type"),
            )
        }

        private fun scopesOf(text: String): Set<String>? {
            val names = text.split(' ').filter(String::isNotEmpty)
            return names.toSet().takeIf { found -> found.isNotEmpty() }
        }
    }
}
