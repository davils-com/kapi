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

private const val OLDER: String = "HTTP/1"

private val defaultPorts: Map<String, Int> = mapOf("http" to 80, "https" to 443)

internal data class Target(val version: String, val scheme: String, val host: String, val port: Int)

internal fun authorityOf(host: String?, target: Target): String {
    val named = host?.run { trim().lowercase() }
    val isMultiplexed = !target.version.startsWith(OLDER, ignoreCase = true)
    val pseudo = "${target.host.lowercase()}:${target.port}".takeIf { isMultiplexed }
    val default = defaultPorts[target.scheme]?.let { port -> ":$port" }
    return (named ?: pseudo).orEmpty().removeSuffix(default.orEmpty())
}
