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

import com.davils.kapi.mcp.server.internal.ResourceUrl
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.collection.immutableSet
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.notEmpty
import com.davils.kore.core.validation.violation.ViolationCode

private const val ORIGIN: String = "absolute https URL without a query or a fragment"

/**
 * What a client without a token learns about an endpoint: who issues tokens for it and for which resource, the
 * metadata of RFC 9728. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class ProtectedResource internal constructor(builder: ProtectedResourceBuilder) : Validatable {
    /**
     * The URL clients reach the endpoint at, which is also the audience their tokens must name.
     *
     * @since 2.3.0
     */
    public val url: String = builder.url

    /**
     * The issuers of the authorization servers that issue tokens for the endpoint.
     *
     * @since 2.3.0
     */
    public val authorizationServers: List<String> = builder.authorizationServers.immutableList()

    /**
     * The scopes a client may ask for.
     *
     * @since 2.3.0
     */
    public val scopes: Set<String> = builder.scopes.immutableSet()

    /**
     * The name of the resource for people, or `null`.
     *
     * @since 2.3.0
     */
    public val name: String? = builder.name

    /**
     * Where a developer reads how to use the resource, or `null`.
     *
     * @since 2.3.0
     */
    public val documentation: String? = builder.documentation

    /**
     * The URL of the metadata, which the endpoint names when it refuses a client.
     *
     * @since 2.3.0
     */
    public val metadataUrl: String get() = ResourceUrl.metadataOf(url)

    override fun ValidationScope.validate() {
        if (!ResourceUrl.isValid(url)) fail(::url, "must be an $ORIGIN", ViolationCode.INVALID)
        notEmpty(::authorizationServers, authorizationServers)
        val areIssuers = authorizationServers.all(ResourceUrl::isValid)
        if (!areIssuers) fail(::authorizationServers, "must each be an $ORIGIN", ViolationCode.INVALID)
        val isLinked = documentation?.let(ResourceUrl::isLink) ?: true
        if (!isLinked) fail(::documentation, "must be an absolute https URL", ViolationCode.INVALID)
    }

    /**
     * Shows the URL and the authorization servers.
     *
     * @return the resource as text.
     * @since 2.3.0
     */
    override fun toString(): String =
        "ProtectedResource(${SafeText.quoted(url)}, authorizationServers=${authorizationServers.map(SafeText::quoted)})"
}
