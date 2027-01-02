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
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.getOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart

internal class SessionHandshakes(
    private val replies: Replies,
    private val versions: Versions,
    private val sessions: SessionBook,
) : Handshakes {
    override suspend fun ask(request: Request, message: Message.Request, flight: Flight): Reply {
        if (message.method == MethodNames.INITIALIZE) return begun(request, message, flight)
        return within(request) { session ->
            when (val stream = session.ask(message, flight)) {
                is Outcome.Success -> replies.answering(message.method, opened(session, stream.value))
                is Outcome.Failure -> replies.refused(stream.failure, message.id)
            }
        }
    }

    override suspend fun tell(request: Request, message: Message): Reply = within(request) { session ->
        session.tell(message)
        replies.accepted
    }

    override suspend fun listen(request: Request): Reply = within(request) { session ->
        val last = request.lastEventId ?: return@within replies.streaming(session.listen())
        val place = session.placeOf(last)
        place?.let { found -> replies.streaming(session.from(found)) } ?: replies.refused(FORGOTTEN)
    }

    override suspend fun end(request: Request): Reply = within(request) { session ->
        sessions.end(session)
        reply(HttpStatus.NO_CONTENT)
    }

    override suspend fun close() {
        sessions.close()
    }

    private suspend fun begun(request: Request, message: Message.Request, flight: Flight): Reply {
        if (request.headers[HeaderNames.SESSION] != null) return replies.refused(BEGUN, message.id)
        return sessions.open(request.principal)?.let { session -> greeted(session, message, flight) }
            ?: replies.refused(FULL, message.id)
    }

    private suspend fun greeted(session: Session, message: Message.Request, flight: Flight): Reply {
        session.open()
        val stream = checkNotNull(session.ask(message, flight).getOrNull()) { "A new session has no request" }
        val messages = stream.after(0)
        val reply = replies.answering(message.method, messages, listOf(HeaderNames.SESSION to session.id))
        if (session.version != null) return reply
        sessions.end(session)
        return replies.answering(message.method, messages)
    }

    private suspend fun within(request: Request, block: suspend (Session) -> Reply): Reply {
        val id = request.headers[HeaderNames.SESSION] ?: return replies.refused(UNNAMED)
        return within(request, sessions.find(id, request.principal), block)
    }

    private suspend fun within(request: Request, session: Session?, block: suspend (Session) -> Reply): Reply {
        if (session == null) return replies.refused(GONE)
        return versionProblem(request, session)?.let(replies::refused) ?: block(session)
    }

    private fun versionProblem(request: Request, session: Session): Refusal? {
        val version = request.headers[HeaderNames.VERSION] ?: return null
        return Refusal(versions.unsupported(version)).takeIf { version != session.version }
    }

    private fun opened(session: Session, stream: EventStream): Flow<Outgoing> {
        val messages = stream.after(0)
        val isPrimed = session.version == ProtocolVersions.HANDSHAKE
        if (!isPrimed) return messages
        return messages.onStart { emit(stream.opening) }
    }

    private companion object {
        val UNNAMED: Refusal = Refusal.request("${HeaderNames.SESSION} is missing")

        val GONE: Refusal = Refusal.request("The session is unknown or has ended", HttpStatus.NOT_FOUND)

        val BEGUN: Refusal = Refusal.request("The session has begun already")

        val FORGOTTEN: Refusal = Refusal.request("The event is no longer known")

        val FULL: Refusal = Refusal.request(
            message = "There are too many sessions",
            status = HttpStatus.SERVICE_UNAVAILABLE,
            headers = listOf("Retry-After" to "60"),
        )
    }
}
