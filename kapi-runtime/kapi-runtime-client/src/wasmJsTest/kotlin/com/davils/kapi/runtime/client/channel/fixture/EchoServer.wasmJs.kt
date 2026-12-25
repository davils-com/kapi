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

@file:OptIn(ExperimentalWasmJsInterop::class)

package com.davils.kapi.runtime.client.channel.fixture

import kotlinx.coroutines.await
import kotlin.js.Promise

private fun started(): Promise<JsAny> = js(
    "import('ws').then(function (ws) { return new Promise(function (resolve) { " +
        "const server = new ws.WebSocketServer({ port: 0, host: '127.0.0.1' }, function () { resolve(server); }); " +
        "server.on('connection', function (socket) { socket.on('message', function (data, isBinary) { " +
        "socket.send(data, { binary: isBinary }); }); }); }); })",
)

private fun portOf(server: JsAny): Int = js("server.address().port")

private fun stop(server: JsAny): Unit = js(
    "{ server.clients.forEach(function (client) { client.terminate(); }); server.close(); }",
)

internal suspend fun <T> withEchoServer(block: suspend (Int) -> T): T {
    val server: JsAny = started().await()
    try {
        return block(portOf(server))
    } finally {
        stop(server)
    }
}
