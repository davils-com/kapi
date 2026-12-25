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

import com.davils.kapi.runtime.client.oauth.OAuthSettings
import com.davils.kontinuity.core.InstanceName

private const val BASE: String = "kapi-oauth-metadata"

private const val SCHEME_END: String = "://"

internal object MetadataName {
    fun of(settings: OAuthSettings): String {
        val issuer = wordsOf(settings.issuer.substringAfter(SCHEME_END))
        val name = "$BASE.client-${wordsOf(settings.clientId)}.at-$issuer"
        return name.takeIf(InstanceName::isValid) ?: BASE
    }

    private fun wordsOf(text: String): String {
        val written = text.lowercase().map { char -> char.takeIf(::isWordChar) ?: ' ' }
        val words = written.joinToString("").split(' ')
        return words.filter(String::isNotEmpty).joinToString("-")
    }

    private fun isWordChar(char: Char): Boolean = char in 'a'..'z' || char in '0'..'9'
}
