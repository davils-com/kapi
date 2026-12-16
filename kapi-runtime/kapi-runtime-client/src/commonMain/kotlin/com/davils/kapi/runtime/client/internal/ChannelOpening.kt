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

import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.channel.ChannelSettings
import com.davils.kapi.runtime.client.channel.CloseKind
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSocketException
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.url
import io.ktor.http.HttpHeaders
import io.ktor.websocket.CloseReason
import io.ktor.websocket.close
import kotlinx.coroutines.withTimeoutOrNull

private const val PROTOCOL: String = "Sec-WebSocket-Protocol"

private const val COOKIE_SEPARATOR: String = "; "

private const val PROTOCOL_SEPARATOR: String = ", "

private const val SWITCHING: Int = 101

private const val GET: String = "GET"

private const val DPOP: String = "DPoP"

private const val DPOP_NONCE: String = "DPoP-Nonce"

private val toHttp: List<Pair<String, String>> = listOf("wss://" to "https://", "ws://" to "http://")

private val toWebSocket: List<Pair<String, String>> = listOf("https://" to "wss://", "http://" to "ws://")

internal class ChannelOpening(private val client: ApiClient) {
    private val settings = client.settings

    private val destinations: Destinations = Destinations(settings.destinations)

    suspend fun open(call: Call, channel: ChannelSettings): Outcome<OpenedChannel, CallFailure> {
        val sockets = client.http.pluginOrNull(WebSockets)
        val unbounded = sockets?.run { maxFrameSize.takeIf { size -> size > channel.maxFrameBytes } }
        val failure = call.refusal
            ?: CallFailure.ChannelsNotInstalled.takeIf { sockets == null }
            ?: unbounded?.let(CallFailure::ChannelFramesUnbounded)
        if (failure != null) return Outcome.Failure(failure)
        return when (val granted = client.authorization.of(call)) {
            is Outcome.Failure -> granted
            is Outcome.Success -> located(handshakeOf(call, granted.value), channel)
        }
    }

    private fun handshakeOf(call: Call, granted: Granted): Handshake =
        Handshake(call = call.withCredentials(granted), binding = granted.binding)

    private suspend fun located(handshake: Handshake, channel: ChannelSettings): Outcome<OpenedChannel, CallFailure> {
        val call = handshake.call
        val base = settings.baseUrl.takeIf(String::isNotEmpty)?.let { found -> found + call.path }
        val raw = call.destination ?: base ?: return Outcome.Failure(CallFailure.BaseUrlMissing)
        return targeted(raw = replaced(raw, toHttp), handshake = handshake, channel = channel)
    }

    private suspend fun targeted(
        raw: String,
        handshake: Handshake,
        channel: ChannelSettings,
    ): Outcome<OpenedChannel, CallFailure> {
        val refusal = destinations.refusal(raw) ?: return opened(
            url = QueryText.built(raw, handshake.call),
            handshake = handshake,
            channel = channel,
        )
        return Outcome.Failure(refusal)
    }

    private fun replaced(url: String, schemes: List<Pair<String, String>>): String {
        val [from, to] = schemes.firstOrNull { [prefix, _] -> url.startsWith(prefix, ignoreCase = true) } ?: return url
        return to + url.substring(from.length)
    }

    private suspend fun opened(
        url: String,
        handshake: Handshake,
        channel: ChannelSettings,
    ): Outcome<OpenedChannel, CallFailure> {
        val limit = settings.timeout.request
        val fallback = channel.closeTimeout * HANDSHAKE_FACTOR
        val binding = handshake.binding
        val opened = attempted {
            val proof = binding?.run { proofs.proof(method = GET, url = url, accessToken = token) }
            val session = withTimeoutOrNull(limit ?: fallback) {
                client.http.webSocketSession {
                    val proven = handshake.copy(proof = proof)
                    prepared(builder = this, url = replaced(url, toWebSocket), handshake = proven)
                    protocolsOf(builder = this, channel = channel)
                }
            }
            session ?: throw HandshakeTimeout()
        }
        return opened.fold(
            onSuccess = { session -> chosen(session = session, channel = channel, binding = binding, url = url) },
            onFailure = { failure -> Outcome.Failure(failureOf(failure)) },
        )
    }

    private fun prepared(builder: HttpRequestBuilder, url: String, handshake: Handshake) {
        val call = handshake.call
        builder.url(url)
        handshake.proof?.let { proof -> builder.headers.append(name = DPOP, value = proof) }
        call.headers.forEach { entry -> builder.headers.append(name = entry.name, value = entry.value) }
        if (call.cookies.isNotEmpty()) {
            val cookies = call.cookies.joinToString(COOKIE_SEPARATOR) { cookie -> cookie.name + "=" + cookie.value }
            builder.headers.append(name = HttpHeaders.Cookie, value = cookies)
        }
    }

    private fun protocolsOf(builder: HttpRequestBuilder, channel: ChannelSettings) {
        if (channel.subprotocols.isNotEmpty()) {
            builder.headers.append(name = PROTOCOL, value = channel.subprotocols.joinToString(PROTOCOL_SEPARATOR))
        }
    }

    private suspend fun chosen(
        session: DefaultClientWebSocketSession,
        channel: ChannelSettings,
        binding: DpopBinding?,
        url: String,
    ): Outcome<OpenedChannel, CallFailure> {
        val headers = session.call.response.headers
        binding?.run { proofs.acceptNonce(url = url, nonce = headers[DPOP_NONCE]) }
        session.pingIntervalMillis = channel.pingInterval.inWholeMilliseconds
        session.timeoutMillis = channel.pongTimeout.inWholeMilliseconds
        session.maxFrameSize = channel.maxFrameBytes
        val protocol = headers[PROTOCOL]
        val isOffered = protocol == null || protocol in channel.subprotocols
        if (isOffered) return Outcome.Success(OpenedChannel(session = session, protocol = protocol))
        session.close(CloseReason(code = CloseKind.ProtocolError.code.toShort(), message = ""))
        return Outcome.Failure(CallFailure.HandshakeRefused(SWITCHING))
    }

    private fun failureOf(failure: Throwable): CallFailure {
        if (failure is HandshakeTimeout) return CallFailure.TimedOut
        val message = (failure as? WebSocketException)?.message.orEmpty()
        val status = message.substringAfterLast(' ').toIntOrNull()
        return status?.let(
            CallFailure::HandshakeRefused,
        ) ?: CallFailure.Unreachable(failure::class.simpleName.orEmpty())
    }

    private class HandshakeTimeout : IllegalStateException("The handshake took too long")

    private data class Handshake(val call: Call, val binding: DpopBinding?, val proof: String? = null)

    private companion object {
        const val HANDSHAKE_FACTOR: Int = 6
    }
}
