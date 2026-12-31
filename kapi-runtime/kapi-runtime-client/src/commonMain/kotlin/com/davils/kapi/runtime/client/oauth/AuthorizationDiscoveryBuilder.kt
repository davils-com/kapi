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

import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRedirect
import io.ktor.client.plugins.pluginOrNull
import kotlin.time.Duration

/**
 * Configures an [AuthorizationDiscovery]. Not thread-safe; what it builds is.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class AuthorizationDiscoveryBuilder internal constructor(private val http: HttpClient) :
    ValidatingBuilder<AuthorizationDiscovery>() {
    override val subject: String get() = "authorization discovery"

    internal val isFollowingRedirects: Boolean get() = http.pluginOrNull(HttpRedirect) != null

    /**
     * See [AuthorizationDiscovery.destinations].
     *
     * @since 2.3.0
     */
    public var destinations: DestinationPolicy = DestinationPolicy.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [AuthorizationDiscovery.timeout].
     *
     * @since 2.3.0
     */
    public var timeout: Duration = OAuthSettingsBuilder.DEFAULT_TIMEOUT
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): AuthorizationDiscovery = AuthorizationDiscovery(http, this)
}
