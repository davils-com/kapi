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
import com.davils.kapi.mcp.protocol.core.RequestMeta
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.MessageReader
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.ParamsReader
import com.davils.kapi.mcp.protocol.server.Conversation
import com.davils.kapi.mcp.server.line.LineServerSettings
import com.davils.kapi.runtime.server.local.LocalOrigin
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.EmptyCoroutineContext

internal class LineTalk(
    private val methods: Methods,
    introductions: Introductions,
    private val settings: LineServerSettings,
    private val writer: LineWriter,
) {
    private val reader: MessageReader = MessageReader(settings.codecs)

    private val versions: Versions = Versions(hasHandshakes = true)

    private val running = MutableStateFlow<Set<JsonPrimitive>>(emptySet())

    private val watch: SessionWatch? = methods.subscriptions?.watch(settings.context, writer::write)

    private val flight: Flight = Flight(
        principal = settings.principal,
        origin = settings.principal
            ?.let { user -> LocalOrigin.Vouched(user, settings.scopes) }
            ?: EmptyCoroutineContext,
        watch = watch,
        volume = methods.volume(),
    )

    private val conversation: Conversation = Conversation(
        introduction = introductions.of(settings.principal),
        service = { request, client -> methods.serve(request, client, flight) },
        outlet = { message, _ -> sent(message) },
        context = settings.context,
    )

    suspend fun run(lines: LineReader) {
        try {
            conversation.open()
            var line = next(lines)
            while (line != null) {
                heard(line.content)
                line = next(lines)
            }
            methods.subscriptions?.end()
            withTimeoutOrNull(settings.drainTimeout) { running.first(Set<JsonPrimitive>::isEmpty) }
        } finally {
            watch?.close()
            withContext(NonCancellable) { conversation.close() }
        }
    }

    private suspend fun next(lines: LineReader): LineReader.Line? = withContext(settings.blocking) { lines.next() }

    private suspend fun heard(content: ByteString?) {
        val text = content?.let(Utf8::textOf) ?: return refuse(JsonNull, UNREADABLE)
        if (text.isBlank()) return
        when (val message = reader.read(text)) {
            is Outcome.Failure -> writer.write(message.failure)
            is Outcome.Success -> taken(message.value)
        }
    }

    private suspend fun taken(message: Message) {
        when (message) {
            is Message.Request -> asked(message)
            is Message.Notification, is Message.Answer -> told(message)
        }
    }

    private suspend fun asked(message: Message.Request) {
        val problem = problemOf(message)
        if (problem != null) return refuse(message.id, problem)
        running.update { ids -> ids + message.id }
        conversation.receive(message)
    }

    private suspend fun told(message: Message) {
        conversation.receive(message)
        ParamsReader.cancelledBy(message)?.let { id -> running.update { ids -> ids - id } }
    }

    private suspend fun sent(message: Message) {
        writer.write(message)
        if (message is Message.Answer) running.update { ids -> ids - message.id }
    }

    private suspend fun refuse(id: JsonPrimitive, failure: ProtocolFailure) {
        writer.write(Message.Answer(id, Outcome.Failure(failure)))
    }

    private fun problemOf(message: Message.Request): ProtocolFailure? =
        when (val meta = RequestMeta.of(message.params)) {
            is Outcome.Failure -> {
                meta.failure
            }

            is Outcome.Success -> {
                REPEATED.takeIf { message.id in running.value }
                    ?: UNGREETED.takeUnless { isGreeted(message, meta.value) }
                    ?: meta.value.takeIf { found -> found.version != null }?.let(versions::problemOf)
            }
        }

    private fun isGreeted(message: Message.Request, meta: RequestMeta): Boolean =
        meta.version != null || message.method in unbound || conversation.version != null

    private companion object {
        val unbound: Set<String> = setOf(MethodNames.INITIALIZE, MethodNames.PING)

        val UNREADABLE: ProtocolFailure =
            ProtocolFailure(ErrorCodes.PARSE, "The message is no UTF-8 or longer than the server takes")

        val REPEATED: ProtocolFailure =
            ProtocolFailure(ErrorCodes.INVALID_REQUEST, "A request with this id runs already")

        val UNGREETED: ProtocolFailure =
            ProtocolFailure(ErrorCodes.INVALID_REQUEST, "The request names no version and no handshake came before it")
    }
}
