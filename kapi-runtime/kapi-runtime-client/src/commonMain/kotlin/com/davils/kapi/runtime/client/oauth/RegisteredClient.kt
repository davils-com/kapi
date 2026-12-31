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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlin.time.Instant

/**
 * A client an authorization server registered (RFC 7591 §3.2.1). It belongs to that issuer and to no other one, so
 * keep it with the issuer. Immutable.
 *
 * @property clientId the identifier the server gave.
 * @property authentication how the client proves itself, [ClientAuthentication.None] for a public one.
 * @property expiresAt when the secret stops to work, or `null` if it never does or there is none.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class RegisteredClient(
    public val clientId: String,
    public val authentication: ClientAuthentication = ClientAuthentication.None,
    public val expiresAt: Instant? = null,
) {
    private val fields: List<Any?> get() = listOf(clientId, authentication, expiresAt)

    /**
     * Compares the identifier, the authentication and the end.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same client.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean = other is RegisteredClient && fields == other.fields

    /**
     * Returns the hash code of the client.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the identifier, never the secret.
     *
     * @return the client as text.
     * @since 2.3.0
     */
    override fun toString(): String = "RegisteredClient(${SafeText.text(clientId)}, $authentication)"
}
