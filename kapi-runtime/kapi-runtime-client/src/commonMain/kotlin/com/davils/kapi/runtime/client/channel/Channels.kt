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

package com.davils.kapi.runtime.client.channel

import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.internal.ChannelDial
import com.davils.kapi.runtime.client.internal.ChannelEngine
import com.davils.kapi.runtime.client.internal.OpenedChannel
import com.davils.kapi.runtime.client.internal.SocketPlugin
import com.davils.kapi.runtime.core.codec.Codec
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SWITCHING: Int = 101

/**
 * Opens the WebSocket channel of [call] by RFC 6455, runs [block] with its session and closes it.
 *
 * The handshake is a call like any other: it passes the interceptors of every phase, the credentials of the client,
 * its protection and its telemetry, and its URL, `ws` and `wss` judged as `http` and `https`, passes the destination
 * policy. It goes out once more after a `401` when a source of its credentials refreshed or a DPoP nonce arrived; it
 * is not retried and follows no redirect. [Call.timeout], then the timeout of the client, then
 * [ChannelSettings.handshakeTimeout] limits it, and an attempt that times out or is cancelled leaves no connection
 * open. The client offers the subprotocols of the spec and refuses a server that chooses another.
 *
 * The `HttpClient` must have the `WebSockets` plugin with limits, or the channel fails before anything is sent:
 *
 * ```kotlin
 * install(WebSockets) {
 *     maxFrameSize = 1_048_576
 *     channels {
 *         incoming = bounded(16)
 *         outgoing = bounded(16)
 *     }
 * }
 * ```
 *
 * The engine of JavaScript takes no `maxFrameSize` and needs `bounded(16, ChannelOverflow.CLOSE)` for `incoming`; in
 * a browser it sends no header of the handshake but the subprotocols, so credentials belong into the query or a
 * cookie there. A server that agrees to an extension, such as `permessage-deflate`, is refused, since an extension
 * unpacks a message before the limits of the channel apply.
 *
 * The block runs in the coroutine of the caller, and so do the reader and the pings, which run when
 * [ChannelSettings.pingInterval] is above zero. When the block returns, the client closes the channel with 1000 after
 * every message [ChannelSession.send] took, and waits at most [ChannelSettings.closeTimeout] until the peer answered.
 * The close of the outcome is 1000 only then; it is 1006 when the peer did not confirm in time, so that messages may
 * be lost, and the close of the peer when it refused with a code of its own. An engine that hides the answer of the
 * peer, such as the one of Java, counts as confirmed once it wrote everything. Whatever the block throws passes on
 * after the channel closed the same way with 1011. A caller that is cancelled ends the connection at once.
 *
 * @receiver the client.
 * @param S the type of the messages the client sends.
 * @param R the type of the messages the client receives.
 * @param T the type of the value of the block.
 * @param call the call of the handshake, such as `GET /chat`.
 * @param spec the messages and settings of the channel.
 * @param block what to do with the open channel.
 * @return the value of the block with how the channel closed, or why it did not open.
 * @since 1.0.0
 */
public suspend fun <S, R : Any, T> ApiClient.channel(
    call: Call,
    spec: ChannelSpec<S, R>,
    block: suspend ChannelSession<S, R>.() -> T,
): ChannelOutcome<T> {
    val mediaType = spec.settings.mediaType
    val codec = settings.codecs.codecFor(mediaType)
        ?: return ChannelOutcome.Failed(CallFailure.ParameterRefused(mediaType.toString()))
    return opened(call = call, spec = spec, codec = codec, block = block)
}

private suspend fun <S, R : Any, T> ApiClient.opened(
    call: Call,
    spec: ChannelSpec<S, R>,
    codec: Codec,
    block: suspend ChannelSession<S, R>.() -> T,
): ChannelOutcome<T> {
    val sockets = SocketPlugin(http)
    val refusal = call.refusal ?: sockets.refusal(spec.settings)
    if (refusal != null) return ChannelOutcome.Failed(refusal)
    return coroutineScope {
        val dial = ChannelDial(
            scope = this,
            settings = spec.settings,
            sockets = sockets,
            timeSource = this@opened.settings.timeSource,
        )
        try {
            val exchange = dialed(call, dial)
            val opened = dial.opened?.takeIf { isSwitched(exchange) }
            opened?.let { found -> ran(opened = found, spec = spec, codec = codec, block = block) }
                ?: ChannelOutcome.Failed(failureOf(exchange))
        } finally {
            dial.hangUp()
        }
    }
}

private fun isSwitched(exchange: Exchange): Boolean = (exchange as? Exchange.Answered)?.status == SWITCHING

private fun failureOf(exchange: Exchange): CallFailure = when (exchange) {
    is Exchange.Answered -> CallFailure.HandshakeRefused(exchange.status)
    is Exchange.Failed -> exchange.failure
}

internal suspend fun <S, R : Any, T> ran(
    opened: OpenedChannel,
    spec: ChannelSpec<S, R>,
    codec: Codec,
    block: suspend ChannelSession<S, R>.() -> T,
): ChannelOutcome<T> = coroutineScope {
    val engine = ChannelEngine(opened = opened, spec = spec, codec = codec)
    val work = launch { engine.run() }
    var isReturned = false
    try {
        val value = ChannelSession(engine, opened.protocol).block()
        isReturned = true
        ChannelOutcome.Completed(value, engine.finish(CloseKind.Normal.code))
    } finally {
        val isFailed = !isReturned && isActive
        if (isFailed) {
            withContext(NonCancellable) { engine.finish(CloseKind.InternalError.code) }
            ensureActive()
        }
        work.cancel()
    }
}
