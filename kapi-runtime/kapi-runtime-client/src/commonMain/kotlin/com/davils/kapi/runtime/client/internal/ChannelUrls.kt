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

package com.davils.kapi.runtime.client.internal

private val schemes: List<Pair<String, String>> = listOf("wss://" to "https://", "ws://" to "http://")

internal object ChannelUrls {
    fun http(url: String): String {
        val [from, to] = schemes.firstOrNull { [prefix, _] -> url.startsWith(prefix, ignoreCase = true) } ?: return url
        return to + url.substring(from.length)
    }
}
