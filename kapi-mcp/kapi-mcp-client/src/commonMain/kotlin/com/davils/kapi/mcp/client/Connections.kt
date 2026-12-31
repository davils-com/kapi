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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.client.internal.LineRoute
import com.davils.kapi.mcp.client.internal.Wiring
import com.davils.kapi.mcp.client.internal.http.HttpRoute
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.RemoteServer
import com.davils.kore.core.validation.report.ValidationException
import io.ktor.client.HttpClient

/**
 * Prepares a connection to a server behind an address of HTTP. It is opened by its first question.
 *
 * ```
 * val server = remoteServer("issues") { endpoint = RemoteEndpoint.Http("https://mcp.example.com/mcp") }
 * val issues = connection(http, server) {
 *     clientName = "my-app"
 *     clientVersion = "1.4.0"
 *     login { grant = Grant.AuthorizationCode(redirectUri, browser) }
 * }
 * val tools = issues.tools()
 * ```
 *
 * @param http sends the requests; it has to be created with `followRedirects = false` and stays the application's.
 * @param server the server.
 * @param configure declares how the connection works.
 * @return the connection.
 * @throws ValidationException if a setting is not valid, or the server is not behind HTTP.
 * @since 2.3.0
 */
public fun connection(
    http: HttpClient,
    server: RemoteServer,
    configure: ConnectionSettingsBuilder.() -> Unit = {},
): Connection {
    val settings = settings(ConnectionSettingsBuilder(server.name, server.endpoint), configure)
    val endpoint = server.endpoint as RemoteEndpoint.Http
    return Connection(settings, Wiring(settings, HttpRoute(http, endpoint)))
}

/**
 * Prepares a connection to a server over a line of the application. It is opened by its first question.
 *
 * @param line the line; the connection opens and closes it.
 * @param name the name of the server, which names its pins and its events.
 * @param configure declares how the connection works.
 * @return the connection.
 * @throws ValidationException if a setting is not valid, or only works over HTTP.
 * @since 2.3.0
 */
public fun connection(
    line: ServerLine,
    name: String,
    configure: ConnectionSettingsBuilder.() -> Unit = {},
): Connection {
    val settings = settings(ConnectionSettingsBuilder(name, endpoint = null), configure)
    return Connection(settings, Wiring(settings, LineRoute(line)))
}

private fun settings(
    builder: ConnectionSettingsBuilder,
    configure: ConnectionSettingsBuilder.() -> Unit,
): ConnectionSettings {
    builder.configure()
    return builder.build()
}
