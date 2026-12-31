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

import com.davils.kapi.runtime.client.internal.Challenges
import com.davils.kapi.runtime.core.response.Headers
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val CHALLENGE: String = "www-authenticate"

/**
 * One challenge of a `WWW-Authenticate` field (RFC 9110 §11.6.1): how a server wants a caller to sign in, and what it
 * says about the credential it refused. Everything in it comes from the server. Immutable.
 *
 * @property scheme the scheme as the server wrote it, such as `Bearer`.
 * @property parameters the parameters, by their names in lower case.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class AuthenticationChallenge internal constructor(
    public val scheme: String,
    public val parameters: Map<String, String>,
) {
    /**
     * Why the credential was refused, such as `insufficient_scope` (RFC 6750 §3.1), or `null`.
     *
     * @since 2.3.0
     */
    public val error: String? get() = parameters["error"]

    /**
     * The scopes a token needs, empty if the server names none.
     *
     * @since 2.3.0
     */
    public val scopes: Set<String>
        get() {
            val names = parameters["scope"].orEmpty().split(' ')
            return names.filter(String::isNotEmpty).toSet()
        }

    /**
     * Where the metadata of the protected resource is published (RFC 9728 §5.1), or `null`.
     *
     * @since 2.3.0
     */
    public val resourceMetadata: String? get() = parameters["resource_metadata"]

    /**
     * Returns whether the challenge is of [name], whatever its case.
     *
     * @param name the scheme, such as `Bearer`.
     * @return whether it is.
     * @since 2.3.0
     */
    public fun isOf(name: String): Boolean = scheme.equals(name, ignoreCase = true)

    /**
     * Shows the scheme and the names of the parameters, never their values.
     *
     * @return the challenge as text.
     * @since 2.3.0
     */
    override fun toString(): String =
        "AuthenticationChallenge(${SafeText.text(scheme)}, ${SafeText.text(parameters.keys.joinToString())})"

    /**
     * Reads challenges.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * Reads every challenge of an answer.
         *
         * @param headers the header fields of the answer.
         * @return the challenges in their order, empty without any.
         * @since 2.3.0
         */
        public fun of(headers: Headers): List<AuthenticationChallenge> = Challenges.of(headers.all(CHALLENGE))
    }
}
