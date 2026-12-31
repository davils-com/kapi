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

/**
 * How a public client introduces itself to an authorization server that registers clients (RFC 7591). Immutable.
 *
 * @property name the name for people, shown when a person signs in.
 * @param redirectUris where the authorization server sends people back to.
 * @property isNative whether the client is a program on the machine of a person rather than a site.
 * @param scopes the scopes it will ask for, empty to leave that open.
 * @property uri the address of a page about the client, or `null`.
 * @property softwareId an identifier every installation of the client shares, or `null`.
 * @property softwareVersion the version of the client, or `null`.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class ClientRegistration(
    public val name: String,
    redirectUris: List<String>,
    public val isNative: Boolean = true,
    scopes: Set<String> = emptySet(),
    public val uri: String? = null,
    public val softwareId: String? = null,
    public val softwareVersion: String? = null,
) {
    /**
     * Where the authorization server sends people back to.
     *
     * @since 2.3.0
     */
    public val redirectUris: List<String> = redirectUris.toList()

    /**
     * The scopes the client will ask for, empty to leave that open.
     *
     * @since 2.3.0
     */
    public val scopes: Set<String> = scopes.toSet()

    /**
     * Shows the name of the client.
     *
     * @return the registration as text.
     * @since 2.3.0
     */
    override fun toString(): String = "ClientRegistration(${SafeText.text(name)})"
}
