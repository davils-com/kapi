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

package com.davils.kapi.mcp.server.internal

internal object ResourceUrl {
    private const val WELL_KNOWN: String = "/.well-known/oauth-protected-resource"

    private const val SEPARATOR: String = "://"

    private val local: List<String> = listOf("http://localhost", "http://127.0.0.1", "http://[::1]")

    fun isValid(url: String): Boolean = isLink(url) && url.none { char -> char in "?#" }

    fun isLink(url: String): Boolean {
        val host = url.substringAfter(SEPARATOR, missingDelimiterValue = "").substringBefore('/')
        val isSecure = url.startsWith("https$SEPARATOR") || local.any { origin -> isBelow(url, origin) }
        return isSecure &&
            host.isNotEmpty() &&
            '@' !in host &&
            url.all { char -> char in '!'..'~' && char !in "\"\\<>{}" }
    }

    fun metadataOf(url: String): String = originOf(url) + metadataPathOf(url)

    fun metadataPathOf(url: String): String = WELL_KNOWN + url.removePrefix(originOf(url)).removeSuffix("/")

    private fun originOf(url: String): String {
        val scheme = url.substringBefore(SEPARATOR)
        val rest = url.substringAfter(SEPARATOR)
        return scheme + SEPARATOR + rest.substringBefore('/')
    }

    private fun isBelow(url: String, origin: String): Boolean =
        url == origin || listOf(":", "/").any { end -> url.startsWith(origin + end) }
}
