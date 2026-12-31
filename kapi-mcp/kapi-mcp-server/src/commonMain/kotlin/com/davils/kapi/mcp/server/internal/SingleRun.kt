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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.server.Conversation
import com.davils.kapi.mcp.protocol.server.Outlet
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

private const val WAITING: Int = 64

@OptIn(DavilsInternal::class, ExperimentalCoroutinesApi::class)
internal class SingleRun(private val request: Message.Request, create: (Outlet) -> Conversation) {
    private val sent: Channel<Message> = Channel(WAITING)

    private val taken: CompletableDeferred<Unit> = CompletableDeferred()

    private val conversation: Conversation = create(Outlet { message, _ -> sent.send(message) })

    private var isHandedOver: Boolean = false

    suspend fun start() {
        conversation.open()
        conversation.receive(request)
    }

    suspend fun next(patience: Duration): Outgoing? = select {
        sent.onReceive { message -> Outgoing.of(message) }
        onTimeout(patience) { null }
    }

    suspend fun answer(): Outgoing {
        var message = Outgoing.of(sent.receive())
        while (!message.isAnswer) message = Outgoing.of(sent.receive())
        return message
    }

    fun handOver(first: Outgoing?, scope: CoroutineScope, patience: Duration): Flow<Outgoing> {
        isHandedOver = true
        scope.launch(start = CoroutineStart.UNDISPATCHED) { closeUnlessTaken(patience) }
        return after(first)
    }

    suspend fun leave() {
        if (!isHandedOver) conversation.close()
    }

    private fun after(first: Outgoing?): Flow<Outgoing> = flow {
        taken.complete(Unit)
        try {
            var message = first ?: Outgoing.of(sent.receive())
            while (!message.isAnswer) {
                emit(message)
                message = Outgoing.of(sent.receive())
            }
            emit(message)
        } finally {
            withContext(NonCancellable) { conversation.close() }
        }
    }

    private suspend fun closeUnlessTaken(patience: Duration) {
        try {
            withTimeoutOrNull(patience) { taken.await() }
        } finally {
            withContext(NonCancellable) { conversation.takeUnless { taken.isCompleted }?.close() }
        }
    }
}
