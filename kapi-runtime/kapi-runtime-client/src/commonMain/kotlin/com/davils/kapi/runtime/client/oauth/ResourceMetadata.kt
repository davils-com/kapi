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
 * What a protected resource publishes about itself (RFC 9728): who issues tokens for it and which scopes it knows.
 * Everything in it comes from the resource. Immutable.
 *
 * @property resource the identifier of the resource, which a token is asked for (RFC 8707); it names the address that
 * was asked for or one above it on the same origin.
 * @property authorizationServers the issuers of the authorization servers, in the order of the resource.
 * @property scopes the scopes the resource knows, empty if it names none.
 * @property name the name for people, or `null`.
 * @property documentation the address of the documentation, or `null`.
 * @property isDpopRequired whether the resource takes only tokens that are bound to a key (RFC 9449).
 * @since 2.3.0
 */
public class ResourceMetadata internal constructor(
    public val resource: String,
    public val authorizationServers: List<String>,
    public val scopes: Set<String>,
    public val name: String?,
    public val documentation: String?,
    public val isDpopRequired: Boolean,
) {
    /**
     * Shows the identifier of the resource.
     *
     * @return the metadata as text.
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    override fun toString(): String = "ResourceMetadata(${SafeText.text(resource)})"
}
