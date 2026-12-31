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

import com.davils.kapi.mcp.protocol.core.header.HeaderNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal class NoHandshakes(private val replies: Replies, private val versions: Versions) : Handshakes {
    override suspend fun ask(request: Request, message: Message.Request, flight: Flight): Reply {
        val named = (message.params["protocolVersion"] as? JsonPrimitive)?.contentOrNull
        val requested = named ?: request.headers[HeaderNames.VERSION].orEmpty()
        return replies.refused(Refusal(versions.unsupported(requested)), message.id)
    }

    override suspend fun tell(request: Request, message: Message): Reply = when (message) {
        is Message.Notification -> replies.accepted
        is Message.Answer, is Message.Request -> replies.refused(Refusal.request("Nothing waits for an answer"))
    }

    override suspend fun listen(request: Request): Reply = replies.refused(noStreams)

    override suspend fun end(request: Request): Reply = replies.refused(noStreams)

    override suspend fun close() = Unit

    companion object {
        val noStreams: Refusal = Refusal.request(
            message = "The endpoint takes messages with POST only",
            status = HttpStatus.METHOD_NOT_ALLOWED,
            headers = listOf("Allow" to "POST"),
        )
    }
}
