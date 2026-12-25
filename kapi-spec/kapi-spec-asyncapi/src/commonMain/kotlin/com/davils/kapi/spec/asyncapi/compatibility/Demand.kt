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

package com.davils.kapi.spec.asyncapi.compatibility

import com.davils.kapi.spec.asyncapi.model.security.ApiKeyScheme
import com.davils.kapi.spec.asyncapi.model.security.HttpApiKeyScheme
import com.davils.kapi.spec.asyncapi.model.security.HttpScheme
import com.davils.kapi.spec.asyncapi.model.security.OAuth2Scheme
import com.davils.kapi.spec.asyncapi.model.security.OAuthFlow
import com.davils.kapi.spec.asyncapi.model.security.OpenIdConnectScheme
import com.davils.kapi.spec.asyncapi.model.security.SecurityScheme
import com.davils.kapi.spec.asyncapi.model.security.SimpleScheme

internal class Demand(val name: String, val scheme: SecurityScheme) {
    val scopes: List<String> = when (scheme) {
        is OAuth2Scheme -> scheme.scopes
        is OpenIdConnectScheme -> scheme.scopes
        is ApiKeyScheme, is HttpApiKeyScheme, is HttpScheme, is SimpleScheme -> emptyList()
    }

    val signature: String = signatureOf(scheme)

    val identity: String
        get() {
            val needed = scopes.sorted().distinct()
            return signature + needed.joinToString(separator = "") { scope -> "${scope.length}:$scope" }
        }

    companion object {
        fun signatureOf(scheme: SecurityScheme): String {
            val details = when (scheme) {
                is ApiKeyScheme -> scheme.placement.keyword
                is HttpApiKeyScheme -> "${scheme.placement.keyword} ${scheme.name}"
                is HttpScheme -> scheme.scheme.lowercase()
                is OAuth2Scheme -> flowsOf(scheme).joinToString()
                is OpenIdConnectScheme -> scheme.openIdConnectUrl
                is SimpleScheme -> ""
            }
            return "${scheme.type.keyword} $details "
        }

        private fun flowsOf(scheme: OAuth2Scheme): List<String> {
            val flows = scheme.flows
            val all = listOf(flows.implicit, flows.password, flows.clientCredentials, flows.authorizationCode)
            return all.map { flow -> flow?.let(::endpointsOf).orEmpty() }
        }

        private fun endpointsOf(flow: OAuthFlow): String = listOf(flow.authorizationUrl, flow.tokenUrl).joinToString()
    }
}
