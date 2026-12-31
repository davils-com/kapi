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

package com.davils.kapi.mcp.client.internal.http

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.MessageReader
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.stream.StreamEvent
import com.davils.kapi.runtime.client.stream.StreamOpening
import com.davils.kapi.runtime.core.framing.ServerSentEventReader
import com.davils.kapi.runtime.core.framing.framingLimits
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.Headers
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.getOrNull
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readString
import kotlinx.io.write
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val CONTENT_TYPE: String = "content-type"

private const val EVENT_STREAM: String = "text/event-stream"

private const val CUT: String = "The stream ended before the answer"

private const val NO_ANSWER: String = "The answer is no message that answers the question"

private const val TOO_LARGE: String = "The answer is larger than allowed"

@OptIn(DavilsInternal::class)
internal class AnswerReader(
    private val request: Message.Request,
    settings: ConnectionSettings,
    private val hasSession: Boolean,
    private val opened: () -> Unit = {},
    private val deliver: suspend (Message, Headers) -> Unit,
) {
    private val messages: MessageReader = MessageReader(settings.codecs)

    private val limit: Int = settings.limits.maxMessageBytes

    private val body: Buffer = Buffer()

    private var events: ServerSentEventReader? = null

    private var headers: Headers = Headers.Empty

    private var fault: Setback? = null

    private var isAnswered: Boolean = false

    var last: String = ""
        private set

    var pause: Duration = 1.seconds
        private set

    fun opened(opening: StreamOpening) {
        headers = opening.headers
        val isStream = opening.headers[CONTENT_TYPE]?.let(MediaType::parseOrNull)?.essence == EVENT_STREAM
        events = isStream.takeIf { found -> found }?.let {
            ServerSentEventReader(
                framingLimits {
                    maxRecordBytes = limit
                    maxEventBytes = limit
                },
            )
        }
        if (events != null) opened()
    }

    suspend fun isDone(event: StreamEvent<ByteString>): Boolean {
        when (event) {
            is StreamEvent.Item -> events?.let { reader -> stream(reader, event.value) } ?: collect(event.value)
            is StreamEvent.Ended -> fault = ended(event.exchange)
            is StreamEvent.Malformed -> fault = Setback(RemoteFailure.Malformed(event.reason))
        }
        return isAnswered || fault != null || event is StreamEvent.Ended
    }

    fun setback(): Setback? {
        val found = fault.takeUnless { isAnswered }
        fault = null
        return found
    }

    private suspend fun stream(reader: ServerSentEventReader, chunk: ByteString) {
        when (val read = reader.feed(chunk)) {
            is Outcome.Failure -> {
                fault = Setback(RemoteFailure.Malformed(TOO_LARGE))
            }

            is Outcome.Success -> {
                last = reader.announcedEventId ?: last
                reader.retry?.let { wait -> pause = wait.milliseconds.coerceAtMost(longest) }
                val texts = read.value.map { event -> event.data }.filter(String::isNotBlank)
                texts.forEach { text -> message(text) }
            }
        }
    }

    private fun collect(chunk: ByteString) {
        body.write(chunk)
        if (body.size > limit) fault = Setback(RemoteFailure.Malformed(TOO_LARGE))
    }

    private suspend fun message(text: String) {
        val message = messages.read(text).getOrNull()
        if (message == null || !isExpected(message)) return
        isAnswered = message is Message.Answer
        deliver(message, headers)
    }

    private fun isExpected(message: Message): Boolean = !isAnswered &&
        when (message) {
            is Message.Answer -> message.id == request.id
            is Message.Request -> hasSession
            is Message.Notification -> true
        }

    private suspend fun ended(exchange: Exchange): Setback? = when (exchange) {
        is Exchange.Failed -> Setbacks.of(exchange.failure)
        is Exchange.Answered -> ended(exchange)
    }

    private suspend fun ended(answered: Exchange.Answered): Setback? {
        if (!Setbacks.isSuccess(answered.status)) return refused(answered)
        if (events == null) message(body.readString())
        val missing = Setback(RemoteFailure.Unreachable(CUT), isPassing = true).takeIf { events != null }
            ?: Setback(RemoteFailure.Malformed(NO_ANSWER))
        return missing.takeUnless { isAnswered }
    }

    private suspend fun refused(answered: Exchange.Answered): Setback? {
        val setback = Setbacks.of(answered, hasSession)
        val text = answered.content.toByteArray().decodeToString()
        val answer = messages.read(text).getOrNull() as? Message.Answer
        val isError = answer?.outcome is Outcome.Failure && !Setbacks.isSettled(answered.status, hasSession)
        if (answer == null || !isError) return setback
        isAnswered = true
        deliver(Message.Answer(request.id, answer.outcome), answered.headers)
        return null
    }

    private companion object {
        private val longest: Duration = 30.seconds
    }
}
