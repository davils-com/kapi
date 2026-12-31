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
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.server.Conversation
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

private const val WAITING: Int = 64

private val introducing: Set<String> = setOf(MethodNames.DISCOVER, MethodNames.INITIALIZE)

internal class SingleRuns(
    private val methods: Methods,
    private val introductions: Introductions,
    private val context: CoroutineContext,
) {
    fun run(message: Message.Request, flight: Flight): Flow<Outgoing> = flow {
        val sent = Channel<Message>(WAITING)
        val conversation = Conversation(
            introduction = introductions.of(flight.principal).takeIf { message.method in introducing }
                ?: introductions.brief,
            service = { request, client -> methods.serve(request, client, flight) },
            outlet = { answer, _ -> sent.send(answer) },
            context = context,
        )
        try {
            conversation.open()
            conversation.receive(message)
            emitAll(
                sent.consumeAsFlow().transformWhile { answer ->
                    emit(Outgoing.of(answer))
                    answer !is Message.Answer
                },
            )
        } finally {
            withContext(NonCancellable) { conversation.close() }
        }
    }
}
