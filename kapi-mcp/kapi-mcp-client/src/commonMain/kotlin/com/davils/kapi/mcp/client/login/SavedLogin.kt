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

package com.davils.kapi.mcp.client.login

import com.davils.kapi.runtime.client.oauth.RegisteredClient
import com.davils.kapi.runtime.core.security.Secret
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * What it takes to be logged in at a server again without a person. It holds secrets, so it belongs into a vault.
 * Immutable.
 *
 * @property address the address of the server; the login is used for no other one.
 * @property resource what the tokens are for, as the server names it.
 * @property issuer who issues the tokens; client and refresh token are sent to nobody else.
 * @property client how the application is known to the issuer.
 * @property refreshToken what gets the next token, or `null` if a person has to log in again.
 * @param scopes the scopes that were asked for.
 * @since 2.3.0
 */
public class SavedLogin(
    public val address: String,
    public val resource: String,
    public val issuer: String,
    public val client: RegisteredClient,
    public val refreshToken: Secret?,
    scopes: Set<String> = emptySet(),
) {
    /**
     * The scopes that were asked for.
     *
     * @since 2.3.0
     */
    public val scopes: Set<String> = scopes.toSet()

    private val fields: List<Any?> get() = listOf(address, resource, issuer, client, refreshToken, scopes)

    override fun equals(other: Any?): Boolean = other is SavedLogin && fields == other.fields

    override fun hashCode(): Int = fields.hashCode()

    @OptIn(DavilsInternal::class)
    override fun toString(): String = "SavedLogin(${SafeText.text(address)}, ${SafeText.text(issuer)})"
}
