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

package com.davils.kapi.runtime.server.fixture

import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.channel.ChannelLimits
import io.ktor.server.application.install
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.routing.Route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.Socket

private const val HOST: String = "127.0.0.1"

internal val engines: Map<String, Serving> = mapOf(
    "CIO" to { routes, block -> onCio(routes = routes, block = block) },
    "Netty" to { routes, block -> onNetty(routes = routes, block = block) },
)

internal suspend fun onNetty(
    settings: ServerSettingsBuilder.() -> Unit = {},
    routes: Route.() -> Unit,
    block: suspend (Int) -> Unit,
) {
    val server = embeddedServer(
        factory = Netty,
        configure = {
            enableHttp2 = true
            enableH2c = true
            connector {
                port = 0
                host = HOST
            }
        },
    ) {
        install(Kapi, settings)
        install(WebSockets) { bound(ChannelLimits.Default) }
        routing { routes() }
    }
    server.startSuspend(wait = false)
    try {
        val connectors = server.engine.resolvedConnectors()
        block(connectors.first().port)
    } finally {
        withContext(NonCancellable) { server.stopSuspend(gracePeriodMillis = 0L, timeoutMillis = 0L) }
    }
}

internal suspend fun sendAndClose(
    port: Int,
    request: String,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    awaited: suspend () -> Unit,
): Unit = withContext(dispatcher) {
    Socket(InetAddress.getByName(HOST), port).use { socket ->
        val output = socket.getOutputStream()
        output.write(request.encodeToByteArray())
        output.flush()
        awaited()
    }
}
