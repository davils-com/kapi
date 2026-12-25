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

private const val SEPARATOR: String = "://"

private const val NOT_IN_HOSTS: String = "/?#@\\\""

internal object Origins {
    const val ANY: String = "*"

    private const val OPAQUE: String = "null"

    fun isValid(origin: String): Boolean {
        val scheme = origin.substringBefore(SEPARATOR, missingDelimiterValue = "")
        val host = origin.substringAfter(SEPARATOR, missingDelimiterValue = "")
        val isLower = origin.all { char -> char in '!'..'~' && char !in 'A'..'Z' }
        val isHost = host.isNotEmpty() && host.none { char -> char in NOT_IN_HOSTS }
        return origin == ANY || origin == OPAQUE || (isLower && isHost && scheme.isNotEmpty())
    }
}
