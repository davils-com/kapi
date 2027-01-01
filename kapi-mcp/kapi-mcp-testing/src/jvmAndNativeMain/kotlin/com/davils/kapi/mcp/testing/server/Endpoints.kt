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

package com.davils.kapi.mcp.testing.server

import com.davils.kapi.mcp.client.Connection
import com.davils.kapi.mcp.client.ConnectionSettingsBuilder
import com.davils.kapi.mcp.client.connection
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.remoteServer
import com.davils.kapi.mcp.server.endpoint.Endpoint
import com.davils.kapi.runtime.core.destination.DestinationPolicy
import com.davils.kapi.runtime.core.destination.destinationPolicy
import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.mount
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.server.application.install
import io.ktor.server.routing.routing
import io.ktor.server.testing.runTestApplication
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

private const val HOST: String = "localhost"

private const val NAME: String = "tested"

private val local: DestinationPolicy = destinationPolicy {
    schemes = setOf("http")
    hosts = setOf(HOST)
}

/**
 * Serves this endpoint in memory and uses it through a connection, so that a test runs through everything a client of
 * the endpoint does: the protocol, the limits, the authorizers and the sessions. No port is opened.
 *
 * ```kotlin
 * val served = endpoint(catalog, serverProfile("notes", "1"))
 * val reply = served.connected { connection -> connection.call("read", arguments) }
 * ```
 *
 * The connection asks for the first host the endpoint answers for and ends with [block]. The endpoint stays open, and
 * whoever made it closes it.
 *
 * @param T what the test wants to know.
 * @param server configures the server of kapi the endpoint is mounted in, such as its authorizers.
 * @param headers what the connection sends with every request, such as `Authorization` with a token of the test.
 * @param configure configures the connection, such as how it answers questions.
 * @param block uses the connection.
 * @return what [block] returns.
 * @since 2.3.0
 */
public suspend fun <T> Endpoint.connected(
    server: ServerSettingsBuilder.() -> Unit = {},
    headers: Map<String, String> = emptyMap(),
    configure: ConnectionSettingsBuilder.() -> Unit = {},
    block: suspend (connection: Connection) -> T,
): T {
    val served = this
    val host = settings.hosts.orEmpty().firstOrNull() ?: HOST
    val results = mutableListOf<T>()
    runTestApplication {
        application {
            install(Kapi, server)
            routing { mount(served) }
        }
        val address = remoteServer(NAME) {
            endpoint = RemoteEndpoint.Http("http://$HOST${served.settings.path}", headers)
        }
        val client = createClient {
            followRedirects = false
            defaultRequest { header(key = HttpHeaders.Host, value = host) }
        }
        client.use { http ->
            val connection = connection(http, address) {
                destinations = local
                configure()
            }
            try {
                results += block(connection)
            } finally {
                withContext(NonCancellable) { connection.close() }
            }
        }
    }
    return results.single()
}
