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
import com.davils.kapi.runtime.server.request.Request

private const val ORIGIN: String = "origin"

private const val HTTPS: String = "https"

private const val SEPARATOR: String = "://"

private val defaultPorts: Map<String, String> = mapOf("http" to ":80", HTTPS to ":443")

internal class OriginCheck(private val allowed: Set<String>?, security: List<List<SchemeUse>>) {
    private val isChecked: Boolean = allowed != null || security.flatten().any(::isAmbient)

    fun admits(request: Request): Boolean {
        val origins = request.headers.all(ORIGIN).map(String::lowercase)
        val listed = allowed.orEmpty()
        val isOpen = !isChecked || Origins.ANY in listed
        return isOpen || origins.all { origin -> origin in listed || isOwn(origin, request) }
    }

    private fun isAmbient(use: SchemeUse): Boolean = when (use.source) {
        CredentialSource.Basic, CredentialSource.Certificate, is CredentialSource.Cookie -> true
        CredentialSource.Bearer, is CredentialSource.Header, is CredentialSource.Query -> false
    }

    private fun isOwn(origin: String, request: Request): Boolean {
        val scheme = origin.substringBefore(SEPARATOR, missingDelimiterValue = "")
        val port = defaultPorts[scheme].orEmpty()
        val host = origin.substringAfter(SEPARATOR, missingDelimiterValue = "").removeSuffix(port)
        val isAsSecure = scheme == HTTPS || request.scheme != HTTPS
        return host.isNotEmpty() && isAsSecure && host == request.authority.removeSuffix(port)
    }
}
