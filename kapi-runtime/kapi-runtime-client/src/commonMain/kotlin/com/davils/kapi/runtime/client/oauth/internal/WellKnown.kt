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

package com.davils.kapi.runtime.client.oauth.internal

import com.davils.kapi.runtime.client.oauth.Discovery

private const val SCHEME_END: String = "://"

private const val OAUTH_PATH: String = "/.well-known/oauth-authorization-server"

private const val OPENID_PATH: String = "/.well-known/openid-configuration"

private const val RESOURCE_PATH: String = "/.well-known/oauth-protected-resource"

internal object WellKnown {
    fun serverPlaces(issuer: String, discovery: Discovery): List<String> {
        val inserted = inserted(url = issuer, place = OAUTH_PATH)
        val appended = issuer.trimEnd('/') + OPENID_PATH
        return when (discovery) {
            Discovery.OAuth -> listOf(inserted)
            Discovery.OpenIdConnect -> listOf(appended)
            Discovery.Any -> listOf(inserted, inserted(url = issuer, place = OPENID_PATH), appended).distinct()
        }
    }

    fun resourcePlaces(url: String): List<String> {
        val address = url.substringBefore('?')
        val inserted = inserted(url = address, place = RESOURCE_PATH)
        return listOf(inserted, originOf(address) + RESOURCE_PATH).distinct()
    }

    private fun inserted(url: String, place: String): String {
        val rest = url.substringAfter(SCHEME_END)
        val path = rest.substringAfter(delimiter = '/', missingDelimiterValue = "").trimEnd('/')
        val suffix = "/$path".takeIf { path.isNotEmpty() }.orEmpty()
        return originOf(url) + place + suffix
    }

    private fun originOf(url: String): String {
        val rest = url.substringAfter(SCHEME_END)
        return url.substringBefore(SCHEME_END) + SCHEME_END + rest.substringBefore('/')
    }
}
