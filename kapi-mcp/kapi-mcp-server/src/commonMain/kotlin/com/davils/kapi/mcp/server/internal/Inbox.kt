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
import com.davils.kapi.mcp.protocol.core.RequestMeta
import com.davils.kapi.mcp.protocol.core.header.HeaderNames
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.MessageReader
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.server.endpoint.EndpointSettings
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.local.LocalOrigin
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome

internal class Inbox(
    settings: EndpointSettings,
    private val replies: Replies,
    private val preflight: Preflight,
    private val runs: SingleRuns,
    private val handshakes: Handshakes,
) {
    private val reader: MessageReader = MessageReader(settings.codecs)

    private val security: List<List<SchemeUse>> = settings.security

    suspend fun take(request: Request): Reply {
        val input = request.input()
        val isHeard = answers.all { type -> input.accept(listOf(type)) != null }
        val content = input.takeIf { isHeard }?.bytes(isRequired = true, mediaTypes = messages)
            ?: return input.refused()
        return read(request, Utf8.textOf(content))
    }

    private suspend fun read(request: Request, text: String?): Reply {
        if (text == null) return replies.refused(UNREADABLE)
        return when (val message = reader.read(text)) {
            is Outcome.Failure -> replies.written(HttpStatus.BAD_REQUEST, message.failure)
            is Outcome.Success -> taken(request, message.value)
        }
    }

    private suspend fun taken(request: Request, message: Message): Reply = when (message) {
        is Message.Request -> asked(request, message)
        is Message.Notification -> replies.accepted.takeIf { isStateless(request) } ?: handshakes.tell(request, message)
        is Message.Answer -> handshakes.tell(request, message)
    }

    private suspend fun asked(request: Request, message: Message.Request): Reply =
        when (val meta = RequestMeta.of(message.params)) {
            is Outcome.Failure -> replies.refused(Refusal(meta.failure), message.id)
            is Outcome.Success -> asked(request, message, meta.value)
        }

    private suspend fun asked(request: Request, message: Message.Request, meta: RequestMeta): Reply {
        val flight = Flight(request.principal, LocalOrigin.Arrived(request, security))
        val isNamed = isStateless(request) && message.method != MethodNames.INITIALIZE
        return when (meta.version != null || isNamed) {
            true -> single(request = request, message = message, meta = meta, flight = flight)
            false -> handshakes.ask(request, message, flight)
        }
    }

    private suspend fun single(request: Request, message: Message.Request, meta: RequestMeta, flight: Flight): Reply {
        val refusal = preflight.refusalOf(request, message, meta)
        if (refusal != null) return replies.refused(refusal, message.id)
        return replies.answering(message.method, runs.run(message, flight))
    }

    private fun isStateless(request: Request): Boolean =
        request.headers[HeaderNames.VERSION] == ProtocolVersions.STATELESS

    private companion object {
        val answers: List<MediaType> = listOf(MediaType.Json, MediaType.parse("text/event-stream"))

        val messages: List<MediaRange> = listOf(MediaRange.Json)

        val UNREADABLE: Refusal = Refusal(ProtocolFailure(ErrorCodes.PARSE, "The message is no UTF-8"))
    }
}
