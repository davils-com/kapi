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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.security.Authorization

internal class Challenges(private val realm: String) {
    fun unauthorized(
        uses: List<SchemeUse>,
        denials: Map<String, Authorization.Denied>,
        resourceMetadata: String? = null,
    ): List<String> {
        val bearer = uses.firstOrNull { use -> use.source == CredentialSource.Bearer }
        val isBasic = uses.any { use -> use.source == CredentialSource.Basic }
        val denial = bearer?.let { use -> denials[use.scheme] }
        val bearerChallenge = bearer?.let { use -> bearerOf(denial) + discoveryOf(use, resourceMetadata) }
        val basicChallenge = """Basic realm="$realm", charset="UTF-8"""".takeIf { isBasic }
        val others = uses.mapNotNull { use -> schemeOf(use.source) }.distinct()
        return listOfNotNull(bearerChallenge, basicChallenge) + others.map(::challengeOf)
    }

    fun unverified(): String = challengeOf(DELIVERY)

    fun forbidden(use: SchemeUse, forbidden: Authorization.Forbidden, resourceMetadata: String? = null): List<String> {
        val isBearer = use.source == CredentialSource.Bearer
        val scope = scopeOf(forbidden.scopes)
        val challenge = """Bearer realm="$realm", error="insufficient_scope"$scope${metadataOf(resourceMetadata)}"""
        return listOfNotNull(challenge.takeIf { isBearer })
    }

    private fun schemeOf(source: CredentialSource): String? = when (source) {
        CredentialSource.Bearer,
        CredentialSource.Basic,
        -> null

        CredentialSource.Certificate -> CERTIFICATE

        is CredentialSource.Header,
        is CredentialSource.Query,
        is CredentialSource.Cookie,
        -> API_KEY
    }

    private fun challengeOf(scheme: String): String = """$scheme realm="$realm""""

    private fun bearerOf(denial: Authorization.Denied?): String {
        val error = denial?.error?.takeIf(::isScopeToken)
        val description = denial?.description?.filter(::isDescriptionChar)
        val errorPart = error?.let { code -> """, error="$code"""" }.orEmpty()
        val descriptionPart = description?.takeIf { error != null }?.let { text -> """, error_description="$text"""" }
        return """Bearer realm="$realm"$errorPart${descriptionPart.orEmpty()}"""
    }

    private fun discoveryOf(use: SchemeUse, resourceMetadata: String?): String {
        if (resourceMetadata == null) return ""
        return scopeOf(use.scopes) + metadataOf(resourceMetadata)
    }

    private fun scopeOf(scopes: Set<String>): String {
        val listed = scopes.filter(::isScopeToken).joinToString(" ")
        return """, scope="$listed"""".takeIf { listed.isNotEmpty() }.orEmpty()
    }

    private fun metadataOf(url: String?): String = url?.let { found -> """, resource_metadata="$found"""" }.orEmpty()

    private fun isScopeToken(text: String): Boolean = text.isNotEmpty() && text.all(::isScopeChar)

    private fun isScopeChar(char: Char): Boolean = char == '!' || char in '#'..'[' || char in ']'..'~'

    private fun isDescriptionChar(char: Char): Boolean = char in ' '..'!' || char in '#'..'[' || char in ']'..'~'

    private companion object {
        const val API_KEY: String = "ApiKey"
        const val CERTIFICATE: String = "ClientCertificate"
        const val DELIVERY: String = "Delivery"
    }
}
