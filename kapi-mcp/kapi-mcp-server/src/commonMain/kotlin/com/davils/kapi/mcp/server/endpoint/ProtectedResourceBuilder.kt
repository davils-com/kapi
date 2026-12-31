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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Declares a [ProtectedResource]. Not thread-safe; the resource it builds is.
 *
 * @since 2.3.0
 */
@DavilsDsl
public class ProtectedResourceBuilder internal constructor(
    internal val url: String,
) : ValidatingBuilder<ProtectedResource>() {
    override val subject: String get() = "protected resource"

    internal val authorizationServers: MutableList<String> = mutableListOf()

    internal val scopes: MutableSet<String> = mutableSetOf()

    /**
     * See [ProtectedResource.name]; `null` by default.
     *
     * @since 2.3.0
     */
    public var name: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ProtectedResource.documentation]; `null` by default.
     *
     * @since 2.3.0
     */
    public var documentation: String? = null
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Names an authorization server that issues tokens for the endpoint. Clients try them in the order they are named.
     *
     * @param issuer the issuer, an absolute URL such as `https://login.example.com`.
     * @since 2.3.0
     */
    public fun authorizationServer(issuer: String) {
        checkOpen()
        authorizationServers += issuer
    }

    /**
     * Names scopes a client may ask for.
     *
     * @param names the scopes.
     * @since 2.3.0
     */
    public fun scopes(vararg names: String) {
        checkOpen()
        scopes += names
    }

    override fun assemble(): ProtectedResource = ProtectedResource(this)
}
