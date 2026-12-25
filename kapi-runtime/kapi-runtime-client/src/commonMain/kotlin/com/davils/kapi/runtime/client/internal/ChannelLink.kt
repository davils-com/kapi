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

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.channel.ChannelClose
import com.davils.kapi.runtime.client.channel.ChannelSettings
import com.davils.kapi.runtime.client.channel.CloseKind
import com.davils.kore.core.failure.attempted
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration

private const val PING_TIMEOUT: String = "Ping timeout"

private val payload: ByteArray = "kapi".encodeToByteArray()

internal class ChannelLink(private val opened: OpenedChannel, private val settings: ChannelSettings) {
    private val session = opened.session

    private val turn: Mutex = Mutex()

    private val ending: CompletableDeferred<ChannelEnd> = CompletableDeferred()

    private val pings: Channel<ByteArray> = Channel(Channel.CONFLATED)

    private val signs: Channel<Unit> = Channel(Channel.CONFLATED)

    val isEnding: Boolean get() = ending.isCompleted

    suspend fun ended(): ChannelEnd = ending.await()

    fun end(close: ChannelClose, cause: ChannelEnd.Cause) {
        ending.complete(ChannelEnd(close, cause))
    }

    suspend fun send(frame: Frame): Boolean = turn.withLock {
        val limit = settings.pingInterval + settings.pongTimeout
        val sent = attempted { withTimeoutOrNull(limit) { offered(frame) } }
        val isStalled = sent.isSuccess && sent.getOrNull() == null
        if (isStalled) end(ChannelClose(code = CloseKind.Abnormal.code, isLocal = true), ChannelEnd.Cause.Cut)
        sent.getOrNull() == true
    }

    suspend fun sendClose(close: ChannelClose) {
        val reason = CloseReason(code = close.code.toShort(), message = close.reason)
        val frame = Frame.Close().takeIf { close.kind == CloseKind.NoStatus } ?: Frame.Close(reason)
        if (close.kind == CloseKind.Abnormal) return
        turn.withLock {
            attempted { session.outgoing.send(frame) }
            attempted { session.flush() }
        }
    }

    fun heard(frame: Frame) {
        signs.trySend(Unit)
        if (frame is Frame.Ping) pings.trySend(frame.data)
    }

    suspend fun answerPings() {
        for (data in pings) attempted { session.outgoing.send(Frame.Pong(data)) }
    }

    suspend fun beat(isHeld: () -> Boolean) {
        if (opened.isManaged || settings.pingInterval == Duration.ZERO) return
        var isAlive = true
        while (isAlive) {
            delay(settings.pingInterval)
            signs.tryReceive()
            isAlive = isAnswered() || isHeld()
        }
        end(
            close = ChannelClose(code = CloseKind.InternalError.code, reason = PING_TIMEOUT, isLocal = true),
            cause = ChannelEnd.Cause.Cut,
        )
    }

    private suspend fun isAnswered(): Boolean {
        val sign = withTimeoutOrNull(settings.pongTimeout) {
            attempted { session.outgoing.send(Frame.Ping(payload)) }
            signs.receive()
        }
        return sign != null
    }

    private suspend fun offered(frame: Frame): Boolean = select {
        ending.onAwait { _ -> false }
        session.outgoing.onSend(frame) { _ -> true }
    }
}
