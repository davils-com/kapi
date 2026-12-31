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
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.client.internal.Carrier
import com.davils.kapi.mcp.client.internal.Login
import com.davils.kapi.mcp.client.internal.LoginAttempts
import com.davils.kapi.mcp.client.internal.Route
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.protocol.core.header.ParameterHeader
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.annotation.DavilsInternal
import io.ktor.client.HttpClient

@OptIn(DavilsInternal::class)
internal class HttpRoute(private val http: HttpClient, private val endpoint: RemoteEndpoint.Http) : Route {
    override val areHeadersSent: Boolean get() = true

    override fun login(settings: ConnectionSettings, events: Emitter<ConnectionEvent>, changed: () -> Unit): Login? {
        val login = settings.login ?: return null
        val attempts = LoginAttempts(http = http, settings = settings, login = login, address = endpoint.url)
        return Login(settings = settings, login = login, attempts = attempts, events = events, changed = changed)
    }

    override fun carriers(
        settings: ConnectionSettings,
        events: Emitter<ConnectionEvent>,
        login: Login?,
        parametersOf: (String) -> List<ParameterHeader>,
    ): () -> Carrier {
        val client = HttpClients.of(http = http, settings = settings, endpoint = endpoint, login = login)
        val calls = HttpCalls(settings = settings, endpoint = endpoint, events = events, parametersOf = parametersOf)
        return { HttpCarrier(settings, client, calls) }
    }
}
