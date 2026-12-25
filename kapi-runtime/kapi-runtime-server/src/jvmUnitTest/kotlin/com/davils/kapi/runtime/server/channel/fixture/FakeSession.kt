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
@file:OptIn(InternalAPI::class)

package com.davils.kapi.runtime.server.channel.fixture

import io.ktor.utils.io.InternalAPI
import io.ktor.websocket.CloseReason
import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketExtension
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.SendChannel
import kotlin.coroutines.CoroutineContext

internal class FakeSession(private val flushed: suspend () -> Unit = {}) : DefaultWebSocketSession {
    val inbound: Channel<Frame> = Channel(Channel.UNLIMITED)

    override val coroutineContext: CoroutineContext = Job()

    override val closeReason: CompletableDeferred<CloseReason?> = CompletableDeferred()

    override var pingIntervalMillis: Long = 0

    override var timeoutMillis: Long = 0

    override var masking: Boolean = false

    override var maxFrameSize: Long = Long.MAX_VALUE

    override val incoming: ReceiveChannel<Frame> get() = inbound

    override val outgoing: SendChannel<Frame> = Channel(Channel.UNLIMITED)

    override val extensions: List<WebSocketExtension<*>> = emptyList()

    override fun start(negotiatedExtensions: List<WebSocketExtension<*>>) = Unit

    override suspend fun flush(): Unit = flushed()

    @Deprecated(
        message = "Use cancel() instead.",
        replaceWith = ReplaceWith("cancel()"),
        level = DeprecationLevel.ERROR,
    )
    override fun terminate() = Unit
}
