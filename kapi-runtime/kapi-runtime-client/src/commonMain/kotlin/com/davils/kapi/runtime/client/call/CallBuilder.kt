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

package com.davils.kapi.runtime.client.call

import com.davils.kapi.runtime.client.internal.FieldText
import com.davils.kapi.runtime.client.internal.QueryText
import com.davils.kapi.runtime.core.codec.multipart.Boundary
import com.davils.kapi.runtime.core.header.IdempotencyKey
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.parameter.ParameterEntry
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterValue
import com.davils.kapi.runtime.core.parameter.cookieEntriesOrNull
import com.davils.kapi.runtime.core.parameter.entriesOrNull
import com.davils.kapi.runtime.core.parameter.headerTextOrNull
import com.davils.kapi.runtime.core.parameter.pathSegmentOrNull
import com.davils.kapi.runtime.core.parameter.queryEntries
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.concurrency.Criticality
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.io.IOException
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

private const val CHUNK: Int = 8_192

private const val QUERY_STRING: String = "querystring"

private const val BODY: String = "body"

private const val TIMEOUT: String = "timeout"

private const val BROKEN: String = "The source of the upload broke before its end"

/**
 * Builds a [Call]; generated clients call it, and an interceptor changes a call through [Call.change].
 *
 * The builder never throws: a value that cannot be written safely, such as a path segment of `..` or a header value
 * with a line break, records the first [CallFailure] as [Call.refusal], and a refused call is never sent, whether the
 * value came before the call was handed to the client or from one of its interceptors. Path parameters are
 * percent-encoded by their style; query parameters are encoded when the call is sent. A builder is not thread-safe.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class CallBuilder internal constructor(internal val operation: String, internal val method: String) {
    private val path: StringBuilder = StringBuilder()

    internal val queryFields: MutableList<QueryField> = mutableListOf()

    internal var rawQuery: String? = null

    internal val headerEntries: MutableList<ParameterEntry> = mutableListOf()

    internal val cookieEntries: MutableList<ParameterEntry> = mutableListOf()

    internal val accepted: MutableList<MediaRange> = mutableListOf()

    internal val alternatives: MutableList<List<SecurityUse>> = mutableListOf()

    internal var content: Body? = null

    internal var refusal: CallFailure? = null

    internal var limits: Timeout? = null

    internal var key: IdempotencyKey? = null

    internal var target: String? = null

    internal var streamed: Upload? = null

    internal var switched: Upgrade? = null

    /**
     * How important the call is when the server or the client cannot serve every call, as the document declares it
     * with `x-kapi-criticality`, or `null` for none; generated clients set it. A
     * [com.davils.kapi.runtime.client.retry.CallThrottle] reads it, and an interceptor may send it to the server, which
     * must not trust it to raise what the caller may do.
     *
     * @since 1.3.0
     */
    public var criticality: Criticality? = null

    /**
     * Whether the call may be sent again with the same effect, as the document declares it with `x-kapi-idempotent`, or
     * `null` to leave it to the method; generated clients set it.
     *
     * With `false` a call is sent once, also a `GET`, a `PUT` or a `DELETE` that does something else each time, such as
     * taking the next entry of a queue. An `idempotencyKey` still lets it be sent again, and so does an answer that
     * proves the server did no work for it.
     *
     * @since 2.1.0
     */
    public var isIdempotent: Boolean? = null

    internal val pathText: String get() = path.toString()

    /**
     * Sends the call to the absolute URL [url] instead of the base URL and the path, such as a webhook or a link.
     *
     * The URL passes the destination policy of the client when the call is sent.
     *
     * @param url the absolute URL.
     * @since 1.0.0
     */
    public fun destination(url: String) {
        target = url
    }

    /**
     * Appends [text] of the path template to the path as it is.
     *
     * @param text a literal part of the path, such as `/pets/`.
     * @since 1.0.0
     */
    public fun path(text: String) {
        path.append(text)
    }

    /**
     * Appends the path parameter [value] written in the style of [format].
     *
     * A value that would make the segment empty, `.` or `..`, or that its style cannot carry unambiguously, refuses the
     * call with [CallFailure.PathRefused].
     *
     * @param format the name and style of the parameter.
     * @param value the value.
     * @since 1.0.0
     */
    public fun path(format: ParameterFormat, value: ParameterValue) {
        val segment = format.pathSegmentOrNull(value)
        if (segment == null) refuse(CallFailure.PathRefused(format.name))
        path.append(segment.orEmpty())
    }

    /**
     * Adds the query parameter [value] written in the style of [format].
     *
     * With [ParameterFormat.isReservedAllowed] the reserved characters and percent-encoded octets of the value are sent
     * as they are, except `#`, `&`, `=` and `+`.
     *
     * A value its style cannot carry unambiguously, such as a list with a pipe inside an item in the pipe-delimited
     * style, refuses the call with [CallFailure.ParameterRefused].
     *
     * @param format the name and style of the parameter.
     * @param value the value.
     * @since 1.0.0
     */
    public fun query(format: ParameterFormat, value: ParameterValue) {
        val written = format.entriesOrNull(value)
        if (written == null) refuse(CallFailure.ParameterRefused(format.name))
        val encoded = format.queryEntries(value).takeIf { format.isReservedAllowed }
        queryFields += written.orEmpty().mapIndexed { index, entry -> QueryField(entry, encoded?.get(index)) }
    }

    /**
     * Adds the query parameter [name] with [value] as it is.
     *
     * A name or value with a lone surrogate, which has no UTF-8, refuses the call with [CallFailure.ParameterRefused].
     *
     * @param name the name.
     * @param value the value, percent-encoded when the call is sent.
     * @since 1.0.0
     */
    public fun query(name: String, value: String) {
        val isSafe = QueryText.isWellFormed(name) && QueryText.isWellFormed(value)
        if (!isSafe) refuse(CallFailure.ParameterRefused(name))
        if (isSafe) queryFields += QueryField(ParameterEntry(name, value))
    }

    /**
     * Sends [text] as the whole query, as a parameter `in: querystring` of OpenAPI 3.2 §4.12.2 with a media type other
     * than `application/x-www-form-urlencoded` writes it, such as the JSON of a value.
     *
     * The text is percent-encoded strictly: every UTF-8 octet but the unreserved characters of RFC 3986 §2.3 is
     * escaped, so `&`, `=`, `+`, `#` and spaces of the text can neither split it into fields nor end the query. The
     * query parameters of [query] and of a credential placed in the query follow it, separated by `&`. A text with a
     * lone surrogate, which has no UTF-8, or a second query string refuses the call with [CallFailure.ParameterRefused]
     * for `querystring`; an empty text sends no query.
     *
     * @param text the serialized value of the parameter, not yet percent-encoded.
     * @since 1.0.0
     */
    public fun queryString(text: String) {
        val encoded = QueryText.encoded(text)
        val isSafe = encoded != null && rawQuery == null
        if (!isSafe) refuse(CallFailure.ParameterRefused(QUERY_STRING))
        if (isSafe) rawQuery = encoded
    }

    /**
     * Adds the header parameter [value] written in the style of [format].
     *
     * A value a header field cannot carry, such as one with a line break, an umlaut or another character that is no
     * printable one of ASCII, or a list with a comma inside an item, refuses the call with
     * [CallFailure.ParameterRefused].
     *
     * @param format the name and style of the parameter.
     * @param value the value.
     * @since 1.0.0
     */
    public fun header(format: ParameterFormat, value: ParameterValue) {
        val text = format.headerTextOrNull(value)
        if (text == null) refuse(CallFailure.ParameterRefused(format.name))
        text?.let { written -> header(name = format.name, value = written) }
    }

    /**
     * Adds the header field [name] with [value].
     *
     * A value holds only the printable characters of ASCII, the space and the tab. A name that is no token of RFC 9110
     * §5.6.2 or a value with any other character, such as a line break or an umlaut, refuses the call with
     * [CallFailure.ParameterRefused], which guards against header injection and against engines that write such a value
     * each in their own way; encode a text that may hold more, such as by RFC 8187.
     *
     * @param name the name of the field.
     * @param value the value.
     * @since 1.0.0
     */
    public fun header(name: String, value: String) {
        val isSafe = FieldText.isToken(name) && FieldText.isValue(value)
        if (!isSafe) refuse(CallFailure.ParameterRefused(name))
        if (isSafe) headerEntries += ParameterEntry(name, value)
    }

    /**
     * Adds the cookie parameter [value] written in the style of [format].
     *
     * The value is percent-encoded, except in the cookie style of OpenAPI 3.2, which writes it as it is. A name that is
     * no token, a value that style cannot carry, such as one with a semicolon that would inject another cookie, or a
     * list whose items could not be told apart refuses the call with [CallFailure.ParameterRefused].
     *
     * @param format the name and style of the parameter.
     * @param value the value.
     * @since 1.0.0
     */
    public fun cookie(format: ParameterFormat, value: ParameterValue) {
        val written = format.cookieEntriesOrNull(value)
        if (written == null) refuse(CallFailure.ParameterRefused(format.name))
        cookieEntries += written.orEmpty()
    }

    /**
     * Adds [range] to the media types the call accepts in an answer, in the order of the document.
     *
     * @param range the media range, such as `application/json`.
     * @since 1.0.0
     */
    public fun accept(range: MediaRange) {
        accepted += range
    }

    /**
     * Sends [body] as the content of the call.
     *
     * @param body the content.
     * @since 1.0.0
     */
    public fun body(body: Body) {
        content = body
    }

    /**
     * Sends [body], the content a codec of the client wrote, such as
     * `encoded(client.encode(serializer, value, MediaType.parse("application/xml")))`.
     *
     * A body that no codec wrote, `null` because no codec of the client writes its media type or the codec could not
     * write the value, refuses the call with [CallFailure.ParameterRefused] for `body`: the call is never sent without
     * the content it was meant to carry.
     *
     * @param body the content, or `null` if no codec wrote it.
     * @since 1.2.0
     */
    public fun encoded(body: Body?) {
        val written = body ?: return refuse(CallFailure.ParameterRefused(BODY))
        content = written
    }

    /**
     * Sends [content] of the media type [contentType].
     *
     * @param contentType the media type.
     * @param content the content.
     * @since 1.0.0
     */
    public fun body(contentType: MediaType, content: ByteString) {
        body(Body(contentType, content))
    }

    /**
     * Streams [chunks] as the content of the call, which then is sent once.
     *
     * With a [length], the client never sends more than it: a chunk that goes beyond it, and [chunks] that end before
     * it, fail the call, and the connection closes.
     *
     * @param contentType the media type.
     * @param chunks the content.
     * @param length the number of bytes, or `null` to send the content in chunks.
     * @since 1.0.0
     */
    public fun upload(contentType: MediaType, chunks: Flow<ByteString>, length: Long? = null) {
        streamed = Upload(contentType, chunks, length)
    }

    /**
     * Streams what [channel] holds as the content of the call, which then is sent once.
     *
     * A [channel] that closes with a failure fails the call instead of ending its content early.
     *
     * @param contentType the media type.
     * @param channel the content; it is read once, when the call is sent.
     * @param length the number of bytes, or `null` to send the content in chunks.
     * @since 1.0.0
     */
    public fun upload(contentType: MediaType, channel: ByteReadChannel, length: Long? = null) {
        val chunks = flow {
            val buffer = ByteArray(CHUNK)
            var count = channel.readAvailable(buffer)
            while (count >= 0) {
                emit(ByteString(buffer, startIndex = 0, endIndex = count))
                count = channel.readAvailable(buffer)
            }
            channel.closedCause?.let { cause -> throw IOException(BROKEN, cause) }
        }
        upload(contentType = contentType, chunks = chunks, length = length)
    }

    /**
     * Switches the call to [protocol] and writes [input] after the switch.
     *
     * @param protocol the protocol of the `Upgrade` field.
     * @param input what the client writes after the switch.
     * @since 1.0.0
     */
    public fun upgrade(protocol: String, input: Flow<ByteString> = emptyFlow()) {
        switched = Upgrade(protocol, input)
    }

    /**
     * Sends the fields [configure] adds as `application/x-www-form-urlencoded`.
     *
     * A field with a lone surrogate, which has no UTF-8, refuses the call with [CallFailure.ParameterRefused].
     *
     * @param configure adds the fields.
     * @since 1.0.0
     */
    public fun form(configure: FormBuilder.() -> Unit) {
        val builder = FormBuilder()
        builder.configure()
        content = builder.build()
        builder.refusal?.let(::refuse)
    }

    /**
     * Sends the parts [configure] adds as `multipart/form-data` of RFC 7578.
     *
     * A part name or a file name with a control character refuses the call with [CallFailure.ParameterRefused], and so
     * does a name or text with a lone surrogate, which has no UTF-8.
     *
     * @param boundary the boundary between the parts; a random one by default, which no content can predict.
     * @param configure adds the parts.
     * @since 1.0.0
     */
    public fun multipart(boundary: Boundary = Boundary.random(), configure: MultipartBuilder.() -> Unit) {
        val builder = MultipartBuilder()
        builder.configure()
        content = builder.build(boundary)
        builder.refusal?.let(::refuse)
    }

    /**
     * Sets the time the call allows itself; a part left `null` is that of the client.
     *
     * @param request the time of the whole request.
     * @param connect the time to connect.
     * @param socket the longest pause between two reads or writes.
     * @since 1.0.0
     */
    public fun timeout(request: Duration? = null, connect: Duration? = null, socket: Duration? = null) {
        val asked = Timeout(request = request, connect = connect, socket = socket)
        if (!asked.parts.all(Duration::isPositive)) refuse(CallFailure.ParameterRefused(TIMEOUT))
        limits = asked
    }

    /**
     * Declares the call idempotent although its method is not, so a resilience policy may retry it.
     *
     * @since 1.0.0
     */
    public fun idempotent() {
        isIdempotent = true
    }

    /**
     * Sends [key] in the field `Idempotency-Key`, so the server recognizes a retry of the call and a resilience policy
     * may retry it whatever its method.
     *
     * @param key the key; a random one by default, which every retry of the call repeats.
     * @since 1.0.0
     */
    public fun idempotencyKey(key: IdempotencyKey = IdempotencyKey.random()) {
        this.key = key
    }

    /**
     * Adds an alternative of the security requirement; the client meets the first alternative it can.
     *
     * @param alternative the schemes that must all be met, each with where its credential goes.
     * @since 1.0.0
     */
    public fun security(alternative: List<SecurityUse>) {
        alternatives += alternative
    }

    internal fun refuse(failure: CallFailure) {
        refusal = refusal ?: failure
    }

    internal fun clearQuery() {
        queryFields.clear()
        rawQuery = null
    }

    internal fun build(): Call = Call(this)

    internal companion object {
        fun from(call: Call): CallBuilder {
            val builder = CallBuilder(operation = call.operation, method = call.method)
            builder.path.append(call.path)
            builder.queryFields += call.queryFields
            builder.rawQuery = call.queryString
            builder.headerEntries += call.headers
            builder.cookieEntries += call.cookies
            builder.accepted += call.accept
            builder.alternatives += call.security
            builder.content = call.body
            builder.refusal = call.refusal
            builder.limits = call.timeout
            builder.isIdempotent = call.isMarkedIdempotent
            builder.key = call.idempotencyKey
            builder.target = call.destination
            builder.streamed = call.upload
            builder.switched = call.upgrade
            builder.criticality = call.criticality
            return builder
        }
    }
}
