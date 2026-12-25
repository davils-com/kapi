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
import com.davils.kapi.runtime.client.channel.ChannelReply
import com.davils.kapi.runtime.client.channel.ChannelSpec
import com.davils.kapi.runtime.client.channel.CloseKind
import com.davils.kapi.runtime.core.codec.Codec
import com.davils.kore.core.failure.isolated
import io.ktor.websocket.Frame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

private const val TEXT: String = "text"

private const val JSON: String = "json"

private const val MOST_REASON_BYTES: Int = 123

private const val FIRST_APPLICATION_CODE: Int = 3_000

private const val LAST_APPLICATION_CODE: Int = 4_999

private val agreeing: Set<Int> = setOf(CloseKind.Normal.code, CloseKind.NoStatus.code)

internal class ChannelEngine<S, R : Any>(
    private val opened: OpenedChannel,
    private val spec: ChannelSpec<S, R>,
    private val codec: Codec,
) {
    private val settings = spec.settings

    private val session = opened.session

    private val link: ChannelLink = ChannelLink(opened, settings)

    private val inbox: Inbox<R> = Inbox(
        capacity = settings.incomingCapacity,
        mostExtra = settings.maxHeldMessages,
        mostBytes = settings.maxMessageBytes,
    )

    private val requests: PendingRequests<R> = PendingRequests(settings.maxPendingRequests, inbox)

    private val ids: MessageIds<S, R> = MessageIds(spec.correlation, codec)

    private val closed: CompletableDeferred<ChannelClose> = CompletableDeferred()

    private val isText: Boolean =
        settings.mediaType.type == TEXT || settings.mediaType.subtype == JSON || settings.mediaType.suffix == JSON

    val incoming: Flow<R> get() = inbox.incoming

    suspend fun run() {
        val reader = ChannelReader(opened = opened, spec = spec, codec = codec, link = link, deliver = ::routed)
        try {
            coroutineScope {
                val reading = launch {
                    reader.read()
                    stopped()
                }
                launch { link.answerPings() }
                launch { link.beat { inbox.isFull } }
                val end = link.ended()
                if (end.cause == ChannelEnd.Cause.Breach) stopped()
                if (end.cause != ChannelEnd.Cause.Cut) {
                    withTimeoutOrNull(settings.closeTimeout) { said(end = end, reading = reading) }
                }
                closed.complete(outcomeOf(end = end, reader = reader))
                coroutineContext.cancelChildren()
            }
        } finally {
            isolated { session.cancel() }
            withContext(NonCancellable) { stopped() }
            closed.complete(ChannelClose(code = CloseKind.Abnormal.code))
        }
    }

    suspend fun send(message: S): Boolean {
        val encoded = encodedOf(message) ?: return false
        return sent(encoded)
    }

    suspend fun request(message: S, timeout: Duration): ChannelReply<R> {
        val encoded = encodedOf(message)
        val request = ids.sent(message, encoded)?.let { id -> PendingRequest<R>(id) }
        val isRegistered = !link.isEnding && request != null && requests.register(request)
        if (request == null || !isRegistered) return ChannelReply.Refused
        try {
            return repliedTo(request = request, encoded = encoded, timeout = timeout)
        } finally {
            withContext(NonCancellable) { requests.release(request) }
        }
    }

    fun close(code: Int, reason: String) {
        val isCode = code == CloseKind.Normal.code || code in FIRST_APPLICATION_CODE..LAST_APPLICATION_CODE
        require(isCode && reason.encodeToByteArray().size <= MOST_REASON_BYTES) {
            "A close names 1000 or a code from 3000 to 4999 and a reason of at most 123 bytes"
        }
        link.end(ChannelClose(code = code, reason = reason, isLocal = true), ChannelEnd.Cause.Asked)
    }

    suspend fun finish(code: Int): ChannelClose {
        link.end(ChannelClose(code = code, isLocal = true), ChannelEnd.Cause.Asked)
        inbox.discard()
        return closed.await()
    }

    private suspend fun repliedTo(
        request: PendingRequest<R>,
        encoded: ByteString?,
        timeout: Duration,
    ): ChannelReply<R> {
        val isSent = encoded != null && sent(encoded)
        if (!isSent) request.settle(null)
        val waited = withTimeoutOrNull(timeout) { Result.success(request.replied()) }
        val reply = waited?.getOrNull()?.let { value -> ChannelReply.Received(value) }
        val unanswered = ChannelReply.TimedOut.takeIf { waited == null } ?: ChannelReply.Closed
        return reply ?: unanswered
    }

    private fun encodedOf(message: S): ByteString? = isolated { codec.encode(spec.sendSerializer, message) }.getOrNull()

    private suspend fun sent(encoded: ByteString): Boolean {
        val bytes = encoded.toByteArray()
        val frame = when (isText) {
            true -> Frame.Text(fin = true, data = bytes)
            false -> Frame.Binary(fin = true, data = bytes)
        }
        return link.send(frame)
    }

    private suspend fun routed(message: R, bytes: ByteString): Boolean {
        val id = ids.received(message, bytes)
        val isReply = id != null && requests.settle(id, message)
        return isReply || inbox.offer(message, bytes.size.toLong())
    }

    private suspend fun said(end: ChannelEnd, reading: Job) {
        if (end.cause != ChannelEnd.Cause.Lost) link.sendClose(end.close)
        reading.join()
    }

    private suspend fun stopped() {
        inbox.close()
        requests.end()
    }

    private fun outcomeOf(end: ChannelEnd, reader: ChannelReader<R>): ChannelClose {
        if (end.cause != ChannelEnd.Cause.Asked) return end.close
        val answer = reader.close
        val isRefused = answer != null && answer.code !in agreeing && answer.code != end.close.code
        val refusal = answer?.takeIf { found -> isRefused && found.code != CloseKind.Abnormal.code }
        val isAnswered = answer != null && !isRefused
        val agreed = end.close.takeIf { isAnswered || isWritten(reader) }
        return refusal ?: agreed ?: ChannelClose(code = CloseKind.Abnormal.code, isLocal = true)
    }

    private fun isWritten(reader: ChannelReader<R>): Boolean {
        val isCancelled = session.coroutineContext[Job]?.isCancelled == true
        return !opened.isFramed && reader.close == null && reader.isDrained && !isCancelled
    }
}
