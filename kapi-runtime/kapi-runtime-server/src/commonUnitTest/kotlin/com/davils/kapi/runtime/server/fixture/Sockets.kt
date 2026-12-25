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
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.Route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readBuffer
import io.ktor.utils.io.readLine
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.io.readString

private const val HOST: String = "127.0.0.1"

private const val CONTENT_LENGTH: String = "Content-Length: "

internal fun WebSockets.WebSocketOptions.bound(limits: ChannelLimits) {
    maxFrameSize = limits.maxFrameBytes.toLong()
    channels {
        incoming = bounded(1)
        outgoing = bounded(1)
    }
}

internal suspend fun onCio(
    settings: ServerSettingsBuilder.() -> Unit = {},
    transport: Application.() -> Unit = {},
    routes: Route.() -> Unit,
    block: suspend (Int) -> Unit,
) {
    val server = embeddedServer(CIO, port = 0, host = HOST) {
        install(Kapi, settings)
        install(WebSockets) { bound(ChannelLimits.Default) }
        transport()
        routing { routes() }
    }
    server.startSuspend(wait = false)
    try {
        val port = server.engine
            .resolvedConnectors()
            .first()
            .port
        block(port)
    } finally {
        withContext(NonCancellable) { server.stopSuspend(gracePeriodMillis = 0L, timeoutMillis = 0L) }
    }
}

internal suspend fun statusLineOf(
    port: Int,
    request: String,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): String = SelectorManager(dispatcher).use { selector ->
    val tcp = aSocket(selector).tcp()
    tcp.connect(HOST, port).use { socket ->
        val output = socket.openWriteChannel(autoFlush = true)
        output.writeFully(request.encodeToByteArray())
        val input = socket.openReadChannel()
        input.readLine().orEmpty()
    }
}

internal suspend fun answerToCut(
    port: Int,
    request: String,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): String = SelectorManager(dispatcher).use { selector ->
    val tcp = aSocket(selector).tcp()
    tcp.connect(HOST, port).use { socket ->
        val input = socket.openReadChannel()
        val output = socket.openWriteChannel()
        output.writeFully(request.encodeToByteArray())
        output.flushAndClose()
        input.readBuffer().readString()
    }
}

internal suspend fun <R> connected(
    port: Int,
    request: String,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    block: suspend (ByteReadChannel) -> R,
): R = SelectorManager(dispatcher).use { selector ->
    val tcp = aSocket(selector).tcp()
    tcp.connect(HOST, port).use { socket ->
        val output = socket.openWriteChannel(autoFlush = true)
        output.writeFully(request.encodeToByteArray())
        block(socket.openReadChannel())
    }
}

internal suspend fun answerOf(input: ByteReadChannel): String {
    val head = mutableListOf<String>()
    do {
        val line = input.readLine().orEmpty()
        head += line
    } while (line.isNotEmpty())
    val length = head.firstNotNullOfOrNull { line ->
        line.substringAfter(delimiter = CONTENT_LENGTH, missingDelimiterValue = "").toLongOrNull()
    }
    val content = input.readBuffer(length ?: 0L).use { body -> body.readString() }
    return head.joinToString("\n") + content
}
