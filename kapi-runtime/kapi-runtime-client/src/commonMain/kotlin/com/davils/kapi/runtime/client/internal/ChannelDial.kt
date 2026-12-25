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

import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.channel.ChannelSettings
import com.davils.kapi.runtime.client.channel.CloseKind
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.failure.isolated
import io.ktor.client.call.body
import io.ktor.client.plugins.websocket.ClientWebSocketSession
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.HttpStatement
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.isSecure
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private const val SWITCHING: Int = 101

private const val EXTENSIONS_SETTING: String = "extensions"

internal class ChannelDial(
    private val scope: CoroutineScope,
    private val settings: ChannelSettings,
    private val sockets: SocketPlugin,
    timeSource: TimeSource,
) {
    private val started: TimeMark = timeSource.markNow()

    private var line: Job? = null

    var opened: OpenedChannel? = null
        private set

    fun left(limit: Duration?): Duration {
        val whole = limit ?: settings.handshakeTimeout
        return (whole - started.elapsedNow()).coerceAtLeast(Duration.ZERO)
    }

    fun prepare(request: HttpRequestBuilder) {
        request.url.protocol = URLProtocol.WSS.takeIf { request.url.protocol.isSecure() } ?: URLProtocol.WS
        settings.subprotocols.forEach { protocol ->
            request.headers.append(name = HttpHeaders.SecWebSocketProtocol, value = protocol)
        }
    }

    suspend fun connect(statement: HttpStatement, read: suspend (HttpResponse) -> Exchange.Answered): Exchange {
        hangUp()
        val answer = CompletableDeferred<Exchange>()
        val connection = scope.launch {
            val ended = attempted {
                statement.execute { response ->
                    answer.complete(judged(response, read(response)))
                    if (opened != null) awaitCancellation()
                }
            }
            ended.exceptionOrNull()?.let { failure -> answer.completeExceptionally(failure) }
        }
        line = connection
        connection.invokeOnCompletion { answer.cancel() }
        try {
            return answer.await()
        } finally {
            if (!answer.isCompleted) connection.cancel()
        }
    }

    fun hangUp() {
        line?.cancel()
        opened = null
    }

    private suspend fun judged(response: HttpResponse, answered: Exchange.Answered): Exchange {
        if (answered.status != SWITCHING) return answered
        val session = attempted { response.body<ClientWebSocketSession>() }
        return session.fold(
            onSuccess = { found -> settled(session = found, response = response, answered = answered) },
            onFailure = { failure -> Exchange.Failed(sockets.refusalOf(failure)) },
        )
    }

    private suspend fun settled(
        session: WebSocketSession,
        response: HttpResponse,
        answered: Exchange.Answered,
    ): Exchange {
        val protocol = response.headers[HttpHeaders.SecWebSocketProtocol]
        val isOffered = protocol == null || protocol in settings.subprotocols
        val isExtended = response.headers[HttpHeaders.SecWebSocketExtensions].orEmpty().isNotBlank()
        val refusal = CallFailure.HandshakeRefused(SWITCHING).takeUnless { isOffered }
            ?: CallFailure.ChannelSettingRefused(EXTENSIONS_SETTING).takeIf { isExtended }
        if (refusal != null) {
            refused(session)
            return Exchange.Failed(refusal)
        }
        val limited = isolated { session.maxFrameSize = settings.maxFrameBytes }
        opened = OpenedChannel(
            session = session,
            protocol = protocol,
            isFramed = sockets.isFramed,
            isManaged = limited.isFailure,
        )
        return answered
    }

    private suspend fun refused(session: WebSocketSession) {
        val reason = CloseReason(code = CloseKind.ProtocolError.code.toShort(), message = "")
        attempted {
            withTimeoutOrNull(settings.closeTimeout) {
                session.outgoing.send(Frame.Close(reason))
                session.flush()
            }
        }
    }
}
