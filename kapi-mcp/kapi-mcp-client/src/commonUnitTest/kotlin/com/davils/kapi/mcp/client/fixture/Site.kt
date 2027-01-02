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
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.remoteServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headers
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeStringUtf8
import io.ktor.utils.io.writer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.coroutines.EmptyCoroutineContext

internal const val ADDRESS: String = "https://mcp.example.com/mcp"

internal const val SERVER: String = "notes"

internal class Site(routes: Routes, private val endpoint: RemoteEndpoint) {
    private val calls: MutableStateFlow<List<Asked>> = MutableStateFlow(emptyList())

    val asked: List<Asked> get() = calls.value

    private val open: CoroutineScope = CoroutineScope(EmptyCoroutineContext)

    private val engine: MockEngine = MockEngine { request ->
        val found = Asked.of(request)
        calls.update { known -> known + found }
        val served = routes.serve(this@Site, found)
        respond(
            content = contentOf(served),
            status = HttpStatusCode.fromValue(served.status),
            headers = headers {
                served.type?.let { type -> append(name = HttpHeaders.ContentType, value = type) }
                served.headers.forEach { [name, value] -> append(name, value) }
            },
        )
    }

    fun methods(): List<String> = asked.map(Asked::method)

    fun count(method: String): Int = methods().count { name -> name == method }

    fun isFirst(asked: Asked): Boolean = count(asked.method) == 1

    fun last(method: String): Asked = asked.last { found -> found.method == method }

    suspend fun <T> connected(
        configure: ConnectionSettingsBuilder.() -> Unit = {},
        block: suspend (Connection) -> T,
    ): T = HttpClient(engine) { followRedirects = false }.use { http ->
        val server = remoteServer(SERVER) { endpoint = this@Site.endpoint }
        val connection = connection(http, server) {
            waitLong()
            configure()
        }
        try {
            block(connection)
        } finally {
            open.coroutineContext.cancelChildren()
        }
    }

    private fun contentOf(served: Served): ByteReadChannel {
        val events = served.live ?: return ByteReadChannel(served.body)
        val writing = open.writer {
            for (event in events) {
                channel.writeStringUtf8("$event\n\n")
                channel.flush()
            }
        }
        return writing.channel
    }

    companion object {
        fun modern(endpoint: RemoteEndpoint = RemoteEndpoint.Http(ADDRESS), configure: Routes.() -> Unit = {}): Site {
            val routes = Routes()
            routes.on(DISCOVER) { asked -> asked.result(discovered()) }
            routes.on(LIST) { asked -> asked.result(toolsOf(toolOf(), timeToLive = MINUTE)) }
            routes.on(CALL) { asked -> asked.result(DONE) }
            routes.configure()
            return Site(routes, endpoint)
        }

        fun older(configure: Routes.() -> Unit = {}): Site = modern {
            on(DISCOVER) { Served(status = 400, body = "Bad Request", type = "text/plain") }
            on(INITIALIZE) { asked -> asked.result(GREETED).copy(headers = mapOf(SESSION_FIELD to SESSION)) }
            on(INITIALIZED) { Served.TAKEN }
            on("DELETE") { Served.TAKEN }
            configure()
        }
    }
}
