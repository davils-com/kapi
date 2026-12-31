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

package com.davils.kapi.mcp.client.fixture

import com.davils.kapi.mcp.client.Connection
import com.davils.kapi.mcp.client.ConnectionSettingsBuilder
import com.davils.kapi.mcp.client.connection
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.remoteServer
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.endpoint.endpoint
import com.davils.kapi.mcp.server.serverProfile
import com.davils.kapi.runtime.core.destination.destinationPolicy
import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.mount
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import io.ktor.server.cio.CIO as Host

private const val MACHINE: String = "127.0.0.1"

internal val profile: ServerProfile = serverProfile(name = "own", version = "1") { }

internal suspend fun visited(
    catalog: Catalog,
    configure: ConnectionSettingsBuilder.() -> Unit,
    server: ServerProfile = profile,
    block: suspend (Connection) -> Unit,
) {
    val served = endpoint(catalog, server)
    val host = embeddedServer(Host, port = 0, host = MACHINE) {
        install(Kapi)
        routing { mount(served) }
    }
    try {
        host.startSuspend(wait = false)
        val connector = host.engine.resolvedConnectors().single()
        connected("http://$MACHINE:${connector.port}/mcp", configure, block)
    } finally {
        withContext(NonCancellable) {
            served.close()
            host.stopSuspend(gracePeriodMillis = 0, timeoutMillis = 0)
        }
    }
}

private suspend fun connected(
    address: String,
    configure: ConnectionSettingsBuilder.() -> Unit,
    block: suspend (Connection) -> Unit,
) {
    HttpClient(CIO) { followRedirects = false }.use { http ->
        val server = remoteServer(SERVER) { endpoint = RemoteEndpoint.Http(address) }
        val connection = connection(http, server) {
            destinations = destinationPolicy {
                schemes = setOf("http")
                hosts = setOf(MACHINE)
            }
            configure()
        }
        block(connection)
        connection.close()
    }
}
