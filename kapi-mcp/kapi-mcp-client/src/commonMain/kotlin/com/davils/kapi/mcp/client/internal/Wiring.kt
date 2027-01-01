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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.client.event.ConnectionTopics
import com.davils.kapi.mcp.client.internal.listening.Hub
import com.davils.kapi.mcp.client.internal.listening.Listener
import com.davils.kapi.mcp.client.internal.listening.Receipts
import com.davils.kapi.mcp.client.listening.ServerChange
import com.davils.kapi.mcp.core.call.LogEntry
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.protocol.core.header.ParameterHeader
import com.davils.kapi.mcp.protocol.core.json.LogJson
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.json.JsonObject

private const val KEPT_CHANGES: Int = 64

private const val KEPT_ENTRIES: Int = 256

@OptIn(DavilsInternal::class)
internal class Wiring(settings: ConnectionSettings, route: Route) {
    private val events: Emitter<ConnectionEvent> = Emitter(settings.events, ConnectionTopics.EVENTS)

    val changes: MutableSharedFlow<DefinitionKind> =
        MutableSharedFlow(extraBufferCapacity = KEPT_CHANGES, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    val logs: MutableSharedFlow<LogEntry> =
        MutableSharedFlow(extraBufferCapacity = KEPT_ENTRIES, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val logLevel: LogLevel? = settings.logLevel

    private val maxLogLength: Int = settings.limits.maxLogLength

    val login: Login? = route.login(settings = settings, events = events, changed = ::expire)

    val guard: Guard = Guard(settings, Fingerprints(), events)

    private val parts: HostParts = HostParts(
        gate = Gate(login),
        guard = guard,
        events = events,
        answerer = Answerer(settings, events),
        receipts = Receipts(),
    )

    val host: Host = Host(
        settings = settings,
        parts = parts,
        desk = Reception(
            answerer = parts.answerer,
            receipts = parts.receipts,
            remote = ::connected,
            log = ::log,
            report = ::report,
        ),
        carriers = route.carriers(
            settings = settings,
            events = events,
            login = login,
            parametersOf = ::parametersOf,
        ),
    )

    val hub: Hub = Hub(
        connection = settings,
        host = host,
        events = events,
        listener = Listener(settings, Asker(settings, host, parts.gate)),
        expire = ::expire,
    )

    val remote: Remote = Remote(
        settings = settings,
        parts = parts,
        host = host,
        updatesOf = hub::updatesOf.takeIf { settings.listening.isEnabled },
        areHeadersSent = route.areHeadersSent,
    )

    private fun connected(): Remote = remote

    private fun expire() {
        remote.expire()
    }

    private fun parametersOf(tool: String): List<ParameterHeader> = remote.parametersOf(tool)

    private fun log(params: JsonObject) {
        val lowest = logLevel ?: return
        val entry = LogJson.entryOrNull(params)?.takeIf { found -> found.level >= lowest } ?: return
        if (JsonLengths.of(params) <= maxLogLength) logs.tryEmit(entry)
    }

    private fun report(change: ServerChange) {
        if (change is ServerChange.Definitions) changes.tryEmit(change.kind)
        hub.tell(change)
    }
}
