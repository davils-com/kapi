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
import com.davils.kapi.mcp.client.ServerLine
import com.davils.kapi.mcp.client.event.ConnectionEvent
import com.davils.kapi.mcp.protocol.core.header.ParameterHeader
import com.davils.konfetti.core.publish.Emitter
import com.davils.kore.core.annotation.DavilsInternal

@OptIn(DavilsInternal::class)
internal class LineRoute(private val line: ServerLine) : Route {
    override val areHeadersSent: Boolean get() = false

    override fun login(settings: ConnectionSettings, events: Emitter<ConnectionEvent>, changed: () -> Unit): Login? =
        null

    override fun carriers(
        settings: ConnectionSettings,
        events: Emitter<ConnectionEvent>,
        login: Login?,
        parametersOf: (String) -> List<ParameterHeader>,
    ): () -> Carrier = { LineCarrier(line, settings) }
}
