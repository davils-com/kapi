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

import com.davils.kapi.mcp.client.ConnectionViolationCodes
import com.davils.kapi.runtime.client.dpop.DpopProofs
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.RegisteredClient
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.positive
import com.davils.kore.core.validation.violation.ViolationCode
import com.davils.krypt.primitive.Crypto
import kotlin.time.Duration

/**
 * How a connection logs in at a server that asks for it, with OAuth 2.1 as the protocol has it: the server names who
 * vouches for its users, the connection finds out how that authorization server works, introduces the application there
 * and gets a token that is good for this server only. Immutable.
 *
 * The application is known to an authorization server by the first of these that is there: a client that was registered
 * by hand ([clients]), the address of its own description ([clientMetadataUrl]) if the authorization server reads it,
 * and a client the connection registers on its own, if [isRegistrationAllowed].
 *
 * The last two count only for a person who logs in. Any other [grant] hands the authorization server something others
 * could use, such as the token of a user, and it is the foreign server that names the authorization server. So such a
 * grant goes only to an issuer in [clients].
 *
 * @since 2.3.0
 */
public class LoginSettings internal constructor(builder: LoginSettingsBuilder) : Validatable {
    /**
     * How to get a token: with a person at a browser, with a person at another device, or without anybody. `null` is
     * not valid. A [Grant.JwtBearer] logs a workload in with the identity its platform gave it, or a user with what the
     * identity provider of the company says of them.
     *
     * @since 2.3.0
     */
    public val grant: Grant? = builder.grant

    /**
     * The clients that were registered by hand, by the issuer they are known to.
     *
     * @since 2.3.0
     */
    public val clients: Map<String, RegisteredClient> = builder.clients.toMap()

    /**
     * The address of the description of the application, which then is its client ID, or `null`.
     *
     * @since 2.3.0
     */
    public val clientMetadataUrl: String? = builder.clientMetadataUrl

    /**
     * Whether the connection may register the application on its own.
     *
     * @since 2.3.0
     */
    public val isRegistrationAllowed: Boolean = builder.isRegistrationAllowed

    /**
     * Whether the application runs on the device of its user, which decides what an authorization server lets it
     * redirect to.
     *
     * @since 2.3.0
     */
    public val isNative: Boolean = builder.isNative

    /**
     * Scopes to ask for besides the ones the server names.
     *
     * @since 2.3.0
     */
    public val scopes: Set<String> = builder.scopes.toSet()

    /**
     * Whether to ask for a refresh token where the authorization server offers one, so that a login lasts.
     *
     * @since 2.3.0
     */
    public val isLasting: Boolean = builder.isLasting

    /**
     * Who vouches, if the server trusts several.
     *
     * @since 2.3.0
     */
    public val issuerChoice: IssuerChoice = builder.issuerChoice ?: IssuerChoice { issuers ->
        issuers.firstOrNull(clients::containsKey) ?: issuers.firstOrNull()
    }

    /**
     * Where logins are kept, or `null` if they end with the application.
     *
     * @since 2.3.0
     */
    public val store: LoginStore? = builder.store

    /**
     * The most logins one question may cause.
     *
     * @since 2.3.0
     */
    public val maxAttempts: Int = builder.maxAttempts

    /**
     * Where the login may send requests to.
     *
     * @since 2.3.0
     */
    public val destinations: DestinationPolicy = builder.destinations

    /**
     * How long an authorization server may take for an answer. A person has no time limit.
     *
     * @since 2.3.0
     */
    public val timeout: Duration = builder.timeout

    /**
     * Binds every token to a key of the application, or `null` for tokens anybody can use who has them.
     *
     * @since 2.3.0
     */
    public val dpop: DpopProofs? = builder.dpop

    /**
     * Makes the random values and digests of the login.
     *
     * @since 2.3.0
     */
    public val crypto: Crypto = builder.crypto

    override fun ValidationScope.validate() {
        if (grant == null) fail(::grant, "must say how to get a token", ConnectionViolationCodes.GRANT_MISSING)
        positive(::maxAttempts, maxAttempts)
        if (!timeout.isPositive()) fail(::timeout, "must be above zero", ViolationCode.OUT_OF_RANGE)
    }

    override fun toString(): String = "LoginSettings(${grant?.name ?: "none"})"
}
