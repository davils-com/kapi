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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.server.endpoint.EndpointSettings
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.local.RequestOrigins
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal

internal class Doorman(settings: EndpointSettings) {
    private val origins: Set<String> = settings.origins

    private val isOpen: Boolean = settings.security.isEmpty() || settings.security.any(List<SchemeUse>::isEmpty)

    private val hosts: Set<String>? = (settings.hosts ?: LOCAL.takeIf { isOpen })
        ?.mapTo(mutableSetOf(), String::lowercase)

    fun refusalOf(request: Request): Refusal? {
        val isServed = hosts?.contains(hostOf(request.authority)) ?: true
        val message = "The server does not answer for this host".takeUnless { isServed }
            ?: "The origin is not allowed".takeUnless { RequestOrigins.areAllowed(request, origins) }
        return message?.let { text -> Refusal.request(text, HttpStatus.FORBIDDEN) }
    }

    private fun hostOf(authority: String): String {
        val host = authority.lowercase().substringAfterLast('@')
        return host.replace(PORT, "")
    }

    private companion object {
        val LOCAL: Set<String> = setOf("localhost", "127.0.0.1", "[::1]")

        val PORT: Regex = Regex(":[0-9]*$")
    }
}
