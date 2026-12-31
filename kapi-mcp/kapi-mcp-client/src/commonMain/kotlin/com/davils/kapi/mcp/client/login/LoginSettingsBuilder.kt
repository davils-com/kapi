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

import com.davils.kapi.runtime.client.dpop.DpopProofs
import com.davils.kapi.runtime.client.oauth.Grant
import com.davils.kapi.runtime.client.oauth.RegisteredClient
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.krypt.primitive.Crypto
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val DEFAULT_ATTEMPTS: Int = 2

/**
 * Declares [LoginSettings]. Not thread-safe; the settings it builds are.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class LoginSettingsBuilder internal constructor() : ValidatingBuilder<LoginSettings>() {
    override val subject: String get() = "login settings"

    internal val clients: MutableMap<String, RegisteredClient> = mutableMapOf()

    /**
     * See [LoginSettings.grant]; has to be set.
     *
     * @since 2.3.0
     */
    public var grant: Grant? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.clientMetadataUrl]; `null` by default.
     *
     * @since 2.3.0
     */
    public var clientMetadataUrl: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.isRegistrationAllowed]; `true` by default.
     *
     * @since 2.3.0
     */
    public var isRegistrationAllowed: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.isNative]; `true` by default.
     *
     * @since 2.3.0
     */
    public var isNative: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.scopes]; empty by default.
     *
     * @since 2.3.0
     */
    public var scopes: Set<String> = emptySet()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.isLasting]; `true` by default.
     *
     * @since 2.3.0
     */
    public var isLasting: Boolean = true
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.issuerChoice]; `null` by default, which takes the first one the application is registered with
     * by hand, else the first one.
     *
     * @since 2.3.0
     */
    public var issuerChoice: IssuerChoice? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.store]; `null` by default.
     *
     * @since 2.3.0
     */
    public var store: LoginStore? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.maxAttempts]; two by default.
     *
     * @since 2.3.0
     */
    public var maxAttempts: Int = DEFAULT_ATTEMPTS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.destinations]; [DestinationPolicy.Default] by default, which allows `https` to public hosts.
     *
     * @since 2.3.0
     */
    public var destinations: DestinationPolicy = DestinationPolicy.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.timeout]; 30 seconds by default.
     *
     * @since 2.3.0
     */
    public var timeout: Duration = 30.seconds
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.dpop]; `null` by default.
     *
     * @since 2.3.0
     */
    public var dpop: DpopProofs? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [LoginSettings.crypto].
     *
     * @since 2.3.0
     */
    public var crypto: Crypto = Crypto()
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Adds a client that was registered by hand.
     *
     * @param issuer the issuer it is known to; it is used with no other one.
     * @param client the client.
     * @since 2.3.0
     */
    public fun client(issuer: String, client: RegisteredClient) {
        checkOpen()
        clients[issuer] = client
    }

    override fun assemble(): LoginSettings = LoginSettings(this)
}
