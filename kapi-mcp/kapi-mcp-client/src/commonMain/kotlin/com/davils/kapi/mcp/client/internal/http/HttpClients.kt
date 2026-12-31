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

package com.davils.kapi.mcp.client.internal.http

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.internal.Login
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.protocol.core.header.HeaderNames
import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.apiClient
import com.davils.kore.core.annotation.DavilsInternal
import io.ktor.client.HttpClient

private const val NAME: String = "mcp"

@OptIn(DavilsInternal::class)
internal object HttpClients {
    fun of(http: HttpClient, settings: ConnectionSettings, endpoint: RemoteEndpoint.Http, login: Login?): ApiClient =
        apiClient(http) {
            name = NAME
            codecs = settings.codecs
            destinations = settings.destinations
            maxResponseBytes = settings.limits.maxMessageBytes.toLong()
            timeSource = settings.timeSource
            events = settings.events
            settings.calls(this)
            sensitiveHeaders = sensitiveHeaders + endpoint.secretHeaders.keys + HeaderNames.SESSION
            login?.let { source -> credentials { scheme(HttpCalls.LOGIN, source) } }
            settings.login?.dpop?.let { proofs -> dpop(HttpCalls.LOGIN, proofs) }
        }
}
