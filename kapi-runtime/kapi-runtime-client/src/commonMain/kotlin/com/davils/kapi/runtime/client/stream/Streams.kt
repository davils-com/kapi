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

package com.davils.kapi.runtime.client.stream

import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.ClientEvent
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.internal.FieldText
import com.davils.kapi.runtime.client.internal.Lines
import com.davils.kapi.runtime.client.internal.Records
import com.davils.kapi.runtime.client.internal.StreamSink
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.framing.EventObjects
import com.davils.kapi.runtime.core.framing.FramingFailure
import com.davils.kapi.runtime.core.framing.ServerSentEvent
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.Headers
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.map
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.DeserializationStrategy

private const val OPENED: String = "opened"

private const val MALFORMED: String = "An item of the stream is not what the document declares"

private const val LAST_EVENT_ID: String = "Last-Event-ID"

private const val CONTENT_TYPE: String = "content-type"

private const val NO_CONTENT: Int = 204

private val json: String = MediaType.Json.toString()

/**
 * Streams the content of [call] as the chunks the server sends, without holding it in memory.
 *
 * The time of the whole request does not apply; the time between two reads does. A call that carries a refusal, has
 * no credential or cannot reach the server ends at once.
 *
 * @receiver the client.
 * @param call the call; it is sent once, without retries.
 * @return the chunks of a successful answer, then [StreamEvent.Ended]; only [StreamEvent.Ended] with the whole answer
 * when the server refused.
 * @since 1.0.0
 */
public fun ApiClient.bytes(call: Call): Flow<StreamEvent<ByteString>> = bytes(call = call, opened = {})

/**
 * Streams the content of [call] as [bytes] does, and hands the status and headers of the response to [opened] before
 * its first chunk.
 *
 * [opened] runs once, when a successful answer opens the stream and before its first chunk enters the flow, so the
 * caller knows the head of the response before it sees any of its content. It does not run when the server refused,
 * whose whole answer arrives in [StreamEvent.Ended], nor when the call ended before an answer. It runs contained: an
 * exception it throws ends the call without reading the body, as [StreamEvent.Ended] with
 * [CallFailure.Aborted] named `opened`, and the response is closed; a cancellation still cancels the flow.
 *
 * @receiver the client.
 * @param call the call; it is sent once, without retries.
 * @param opened receives the head of the response that opened the stream.
 * @return the chunks of a successful answer, then [StreamEvent.Ended]; only [StreamEvent.Ended] with the whole answer
 * when the server refused.
 * @since 1.5.0
 */
public fun ApiClient.bytes(call: Call, opened: suspend (StreamOpening) -> Unit): Flow<StreamEvent<ByteString>> =
    channelFlow {
        val sink = StreamSink(
            accept = { chunk ->
                send(StreamEvent.Item(chunk))
                null
            },
            open = { status, headers ->
                val opening = StreamOpening(status = status, headers = headers)
                val result = attempted { opened(opening) }
                result.exceptionOrNull()?.let { CallFailure.Aborted(OPENED) }
            },
        )
        send(StreamEvent.Ended(streamed(call, sink)))
    }

/**
 * Streams the content of [call] as lines ended by a line feed, with a carriage return before it removed.
 *
 * A line longer than the `maxRecordBytes` of the framing limits of the client ends the stream with
 * [CallFailure.TooLarge], after the lines before it; nothing is cut silently.
 *
 * @receiver the client.
 * @param call the call; it is sent once, without retries.
 * @return the lines, then [StreamEvent.Ended].
 * @since 1.0.0
 */
public fun ApiClient.lines(call: Call): Flow<StreamEvent<String>> = channelFlow {
    val limit = settings.framing.maxRecordBytes
    val lines = Lines(limit)
    val sink = StreamSink(
        accept = { chunk ->
            lines.accept(chunk.toByteArray()).forEach { line -> send(StreamEvent.Item(line)) }
            CallFailure.TooLarge(limit.toLong()).takeIf { lines.isOverLimit }
        },
        finish = {
            lines.rest().forEach { line -> send(StreamEvent.Item(line)) }
            null
        },
    )
    send(StreamEvent.Ended(streamed(call, sink)))
}

/**
 * Streams the content of [call] as JSON records of [framing], each read as [deserializer] by the codecs of the client.
 *
 * A record that is not what [deserializer] expects is [StreamEvent.Malformed] and the stream goes on; a record longer
 * than the framing limits of the client or text that is no UTF-8 ends the stream with [CallFailure.Framing].
 *
 * @receiver the client.
 * @param T the type of the records.
 * @param deserializer the deserializer of a record.
 * @param call the call; it is sent once, without retries.
 * @param framing how the records are framed; JSON Lines by default.
 * @return the records, then [StreamEvent.Ended].
 * @since 1.0.0
 */
public fun <T> ApiClient.records(
    deserializer: DeserializationStrategy<T>,
    call: Call,
    framing: RecordFraming = RecordFraming.JsonLines,
): Flow<StreamEvent<T>> = channelFlow {
    val records = Records(framing, settings.framing)
    val deliver: suspend (Outcome<List<String>, FramingFailure>) -> CallFailure? = { outcome ->
        handled(outcome) { record -> send(decoded(deserializer = deserializer, text = record, id = null, type = null)) }
    }
    val sink = StreamSink(accept = { chunk -> deliver(records.feed(chunk)) }, finish = { deliver(records.finish()) })
    send(StreamEvent.Ended(streamed(call, sink)))
}

/**
 * Streams the server-sent events of [call] by the event source of the WHATWG HTML standard.
 *
 * The answer is read as a stream only when it is successful and of the media type `text/event-stream`; an event
 * longer than the framing limits of the client ends the stream with [CallFailure.Framing]. With [reconnection], the
 * stream reconnects as [Reconnection] describes, with `Last-Event-ID`, the `retry` of the server and a bounded number
 * of reconnections, each reported as [ClientEvent.Reconnecting].
 *
 * @receiver the client.
 * @param call the call; it is sent once per connection, without retries.
 * @param reconnection how the stream reconnects, or `null` to end it with its first connection.
 * @return the events with their IDs and types, then [StreamEvent.Ended] with how the last connection ended.
 * @since 1.0.0
 */
public fun ApiClient.events(call: Call, reconnection: Reconnection? = null): Flow<StreamEvent<ServerSentEvent>> =
    channelFlow {
        val source = EventSource(client = this@events, call = call)
        val deliver: suspend (ServerSentEvent) -> Unit = { event ->
            send(StreamEvent.Item(event, id = event.id, type = event.type))
        }
        val ended = reconnection?.let { found -> source.reconnecting(found, deliver) } ?: source.connect(deliver)
        send(StreamEvent.Ended(ended))
    }

/**
 * Streams the server-sent events of [call] like [events], with the data of each read as [deserializer] by the JSON
 * codec of the client.
 *
 * Data that is not what [deserializer] expects is [StreamEvent.Malformed] and the stream goes on.
 *
 * @receiver the client.
 * @param T the type of the data.
 * @param deserializer the deserializer of the data of an event.
 * @param call the call.
 * @param reconnection how the stream reconnects, or `null`.
 * @return the events, then [StreamEvent.Ended].
 * @since 1.0.0
 */
public fun <T> ApiClient.events(
    deserializer: DeserializationStrategy<T>,
    call: Call,
    reconnection: Reconnection? = null,
): Flow<StreamEvent<T>> = events(call, reconnection).map { event ->
    val ended = event as? StreamEvent.Ended
    ended ?: (event as StreamEvent.Item<ServerSentEvent>).let { found ->
        decoded(deserializer = deserializer, text = found.value.data, id = found.id, type = found.type)
    }
}

/**
 * Streams the server-sent events of [call] like [events], with each whole event read as [deserializer], as the
 * `itemSchema` of OpenAPI 3.2 describes it: an object with the fields `data`, `event`, `id` and `retry`.
 *
 * An event that names no type has the type `message`; its object has no field `event` unless [deserializer] needs one.
 * The `id` is the last event ID of the stream, as the WHATWG HTML standard defines it. An event that is not what
 * [deserializer] expects is [StreamEvent.Malformed] and the stream goes on.
 *
 * @receiver the client.
 * @param T the type of an event.
 * @param deserializer the deserializer of an event, which reads an object.
 * @param call the call.
 * @param reconnection how the stream reconnects, or `null`.
 * @return the events, then [StreamEvent.Ended].
 * @since 2.1.0
 */
public fun <T> ApiClient.itemEvents(
    deserializer: DeserializationStrategy<T>,
    call: Call,
    reconnection: Reconnection? = null,
): Flow<StreamEvent<T>> = events(call, reconnection).map { event ->
    val ended = event as? StreamEvent.Ended
    ended ?: whole(deserializer, (event as StreamEvent.Item<ServerSentEvent>).value)
}

private fun <T> ApiClient.whole(deserializer: DeserializationStrategy<T>, event: ServerSentEvent): StreamEvent<T> {
    val items = EventObjects.objectsOf(event)
    val read = items.map { item ->
        decoded(deserializer = deserializer, text = item.toString(), id = event.id, type = event.type)
    }
    return read.firstOrNull { found -> found is StreamEvent.Item } ?: read.first()
}

private fun <T> ApiClient.decoded(
    deserializer: DeserializationStrategy<T>,
    text: String,
    id: String?,
    type: String?,
): StreamEvent<T> = when (val decoding = settings.codecs.decode(deserializer, text.encodeToByteString(), json)) {
    is Decoding.Decoded -> StreamEvent.Item(decoding.value, id = id, type = type)
    is Decoding.Failed -> StreamEvent.Malformed(MALFORMED)
}

internal suspend fun <R> handled(outcome: Outcome<List<R>, FramingFailure>, each: suspend (R) -> Unit): CallFailure? =
    when (outcome) {
        is Outcome.Failure -> {
            CallFailure.Framing(outcome.failure)
        }

        is Outcome.Success -> {
            outcome.value.forEach { item -> each(item) }
            null
        }
    }

internal fun resumed(call: Call, lastId: String?): Call {
    val resumable = lastId?.takeIf(FieldText::isValue) ?: return call
    return call.change {
        headerEntries.removeAll { entry -> entry.name.equals(LAST_EVENT_ID, ignoreCase = true) }
        if (resumable.isNotEmpty()) header(name = LAST_EVENT_ID, value = resumable)
    }
}

internal fun isEventStream(status: Int, headers: Headers): Boolean {
    val type = headers[CONTENT_TYPE]?.let(MediaType::parseOrNull)
    return StreamSink.isOpened(status) && status != NO_CONTENT && type?.essence == MediaType.EventStream.essence
}
