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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.core.header.HeaderNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal

internal class StatelessHandshakes(
    private val replies: Replies,
    private val versions: Versions,
    private val runs: SingleRuns,
    private val others: Handshakes = NoHandshakes(replies, versions),
) : Handshakes by others {
    override suspend fun ask(request: Request, message: Message.Request, flight: Flight): Reply {
        val version = request.headers[HeaderNames.VERSION] ?: ProtocolVersions.UNNAMED
        val isSpoken = message.method == MethodNames.INITIALIZE || version in ProtocolVersions.handshakes
        if (!isSpoken) return replies.refused(Refusal(versions.unsupported(version)), message.id)
        return replies.answering(message.method, runs.run(message, flight))
    }
}
