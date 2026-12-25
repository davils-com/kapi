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

import com.davils.kapi.runtime.client.ClientEvent
import com.davils.kapi.runtime.client.ClientSettings
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.RequestAttributes
import com.davils.kapi.runtime.client.call.Timeout
import com.davils.kapi.runtime.client.pipeline.RoundTrip
import com.davils.kapi.runtime.client.redirect.RedirectPolicy
import com.davils.kapi.runtime.core.destination.Destination
import com.davils.kapi.runtime.core.parameter.ParameterEntry
import com.davils.kapi.runtime.core.response.Headers
import com.davils.kapi.runtime.core.response.headersOf
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.outcome.Outcome
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteArray
import kotlin.time.Duration

private const val COOKIE_SEPARATOR: String = "; "

private const val ACCEPT_SEPARATOR: String = ", "

private const val DPOP: String = "DPoP"

private const val DPOP_NONCE: String = "DPoP-Nonce"

private const val LOCATION: String = "location"

private const val CHUNK: Int = 8_192

private val redirectStatuses: Set<Int> = setOf(301, 302, 303, 307, 308)

internal class Transport(
    private val http: HttpClient,
    private val settings: ClientSettings,
    private val telemetry: ClientTelemetry,
) {
    private val destinations: Destinations = Destinations(settings.destinations)

    private val codings: ClientCodings = ClientCodings(settings)

    suspend fun send(trip: RoundTrip, declared: Call, carriage: Carriage): Exchange {
        val limits = (trip.call.timeout ?: Timeout()).under(settings.timeout)
        val delivery = Delivery(trip = trip, declared = declared, limits = limits, carriage = carriage)
        val left = carriage.left(limits.request).takeIf { carriage.sink == null }
        val limit = left ?: return delivered(delivery)
        return withTimeoutOrNull(limit) { delivered(delivery) } ?: Exchange.Failed(CallFailure.TimedOut)
    }

    private suspend fun delivered(delivery: Delivery): Exchange {
        val trip = delivery.trip
        val base = settings.baseUrl.takeIf(String::isNotEmpty)?.let { found -> found + trip.call.path }
        val raw = trip.call.destination ?: base ?: return Exchange.Failed(CallFailure.BaseUrlMissing)
        val target = raw.takeIf { delivery.dial == null } ?: ChannelUrls.http(raw)
        return when (val first = firstOf(delivery, target)) {
            is Outcome.Failure -> Exchange.Failed(first.failure)
            is Outcome.Success -> followed(first.value, delivery)
        }
    }

    private suspend fun firstOf(delivery: Delivery, raw: String): Outcome<Outgoing, CallFailure> {
        val refusal = destinations.refusal(raw) ?: return builtOf(delivery, raw)
        return Outcome.Failure(refusal)
    }

    private fun builtOf(delivery: Delivery, raw: String): Outcome<Outgoing, CallFailure> {
        val trip = delivery.trip
        val url = QueryText.built(raw, trip.call)
        return Outcome.Success(Outgoing.first(trip = trip, url = url, guardedNames = guardedNamesOf(delivery)))
    }

    private fun guardedNamesOf(delivery: Delivery): Set<String> {
        val [trip, declared] = delivery
        val granted = trip.granted.headers
        val added = namesOf(trip.call.headers - declared.headers.toSet() - granted.toSet())
        val carried = settings.redirects?.crossOriginHeaders.orEmpty()
        return namesOf(granted) + settings.sensitiveHeaders.map(String::lowercase) + (added - carried)
    }

    private fun namesOf(entries: List<ParameterEntry>): Set<String> =
        entries.map { entry -> entry.name.lowercase() }.toSet()

    private suspend fun followed(first: Outgoing, delivery: Delivery): Exchange {
        val policy = settings.redirects?.takeIf { delivery.dial == null } ?: return once(first, delivery)
        val origin = Destinations.destinationOf(Url(first.url))
        var exchange = once(first, delivery)
        var next = hopOf(current = first, exchange = exchange, origin = origin, policy = policy)
        var url: String? = null
        var hops = 0
        while (next != null && hops < policy.maxHops) {
            hops += 1
            reportHop(delivery = delivery, hop = next, number = hops)
            url = next.outgoing.url
            exchange = once(next.outgoing, delivery)
            next = hopOf(current = next.outgoing, exchange = exchange, origin = origin, policy = policy)
        }
        val placed = Whereabouts.placed(exchange, url)
        return placed.takeIf { next == null } ?: Exchange.Failed(CallFailure.TooManyRedirects(policy.maxHops))
    }

    private fun reportHop(delivery: Delivery, hop: Hop, number: Int) {
        telemetry.emit {
            ClientEvent.Redirected(
                api = settings.name,
                operation = delivery.trip.call.operation,
                status = hop.status,
                hop = number,
                isCrossOrigin = !hop.isSameOrigin,
            )
        }
    }

    private fun hopOf(current: Outgoing, exchange: Exchange, origin: Destination, policy: RedirectPolicy): Hop? {
        val answered = (exchange as? Exchange.Answered)?.takeIf { found -> found.status in redirectStatuses }
        val location = answered?.run { headers[LOCATION] }
        val resolved = location?.let { found -> resolvedOrNull(base = current.url, location = found) }
        val isSameOrigin = resolved?.let { found -> origin.isSameOrigin(found.second) } == true
        val isAllowed = isSameOrigin || policy.isCrossOriginAllowed
        val status = answered?.status ?: 0
        val next = resolved?.takeIf { isAllowed }?.let { found ->
            current.redirected(
                status,
                found.first,
                isSameOrigin,
            )
        }
        return next?.let { found -> Hop(outgoing = found, status = status, isSameOrigin = isSameOrigin) }
    }

    private fun resolvedOrNull(base: String, location: String): Pair<String, Destination>? =
        isolated { resolvedOf(base = base, location = location) }.getOrNull()

    private fun resolvedOf(base: String, location: String): Pair<String, Destination> {
        val url = References.resolve(base = base, reference = location)
        return url to Destinations.destinationOf(Url(url))
    }

    private suspend fun once(outgoing: Outgoing, delivery: Delivery): Exchange {
        val refusal = destinations.refusal(outgoing.url) ?: return exchanged(outgoing, delivery)
        return Exchange.Failed(refusal)
    }

    private suspend fun exchanged(outgoing: Outgoing, delivery: Delivery): Exchange {
        var isSent = false
        val result = attempted {
            val binding = outgoing.binding
            val proof = binding?.let { [proofs, token] ->
                proofs.proof(method = outgoing.method, url = outgoing.url, accessToken = token)
            }
            val statement = http.prepareRequest {
                build(request = this, outgoing = outgoing, proof = proof, delivery = delivery)
                delivery.dial?.prepare(request = this)
            }
            isSent = true
            val dialed = delivery.dial?.run { connect(statement) { response -> greeted(response, outgoing) } }
            dialed ?: opened(outgoing, delivery) { arrived ->
                statement.execute { response ->
                    arrived()
                    received(response, outgoing, delivery)
                }
            }
        }
        return result.getOrElse { failure -> Exchange.Failed(BreakReason.of(failure, isSent)) }
    }

    private suspend fun opened(
        outgoing: Outgoing,
        delivery: Delivery,
        block: suspend (arrived: () -> Unit) -> Exchange,
    ): Exchange {
        val pause = delivery.limits.socket.takeIf { outgoing.body == null && outgoing.upload == null }
        if (pause == null) return block {}
        return HeadWait((delivery.limits.connect ?: Duration.ZERO) + pause).within(block)
    }

    private fun build(request: HttpRequestBuilder, outgoing: Outgoing, proof: String?, delivery: Delivery) {
        request.method = HttpMethod.parse(outgoing.method)
        RequestUrl.place(request.url, outgoing.url)
        request.expectSuccess = false
        outgoing.headers.forEach { entry -> request.headers.append(name = entry.name, value = entry.value) }
        if (outgoing.cookies.isNotEmpty()) {
            val value = outgoing.cookies.joinToString(COOKIE_SEPARATOR) { cookie -> cookie.name + "=" + cookie.value }
            request.headers.append(name = HttpHeaders.Cookie, value = value)
        }
        if (outgoing.accept.isNotEmpty()) {
            request.headers.append(name = HttpHeaders.Accept, value = outgoing.accept.joinToString(ACCEPT_SEPARATOR))
        }
        proof?.let { found -> request.headers.append(name = DPOP, value = found) }
        codings.accepted(outgoing, isStreamed = delivery.sink != null)?.let { tokens ->
            request.headers.append(name = HttpHeaders.AcceptEncoding, value = tokens)
        }
        limitsOf(request, delivery)
        codings.requestCodingOf(outgoing)?.let { coding ->
            request.headers.append(name = HttpHeaders.ContentEncoding, value = coding)
        }
        contentOf(outgoing)?.let { content -> request.setBody(content) }
        outgoing.upgrade?.let { upgrade -> request.attributes.put(RequestAttributes.upgrade, upgrade) }
    }

    private fun contentOf(outgoing: Outgoing): OutgoingContent? {
        val upload = outgoing.upload?.let(::UploadContent)
        val body = outgoing.body?.let { found -> codings.bodyContentOf(found.content, found.contentType.toString()) }
        return upload ?: body
    }

    private fun limitsOf(request: HttpRequestBuilder, delivery: Delivery) {
        val limits = delivery.limits
        val isMeasured = delivery.sink != null || limits.request != null
        if (!isMeasured && limits.connect == null && limits.socket == null) return
        request.timeout {
            requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS.takeIf { isMeasured }
            connectTimeoutMillis = limits.connectMillis
            socketTimeoutMillis = limits.socketMillis
        }
    }

    private suspend fun greeted(response: HttpResponse, outgoing: Outgoing): Exchange.Answered = Exchange.Answered(
        status = response.status.value,
        headers = headersOf(response, outgoing),
        content = ByteString(),
    )

    private suspend fun headersOf(response: HttpResponse, outgoing: Outgoing): Headers {
        outgoing.binding?.run { proofs.acceptNonce(url = outgoing.url, nonce = response.headers[DPOP_NONCE]) }
        return headersOf(codings.headersOf(response), settings.sensitiveHeaders)
    }

    private suspend fun received(response: HttpResponse, outgoing: Outgoing, delivery: Delivery): Exchange {
        val headers = headersOf(response, outgoing)
        val status = response.status.value
        val streaming = delivery.sink?.takeIf { found -> found.isStreamed(status, headers) }
        val pause = delivery.limits.socket
        if (streaming == null) return answered(response, headers, pause)
        return streamed(
            response = response,
            headers = headers,
            sink = streaming,
            pause = pause,
        )
    }

    private suspend fun streamed(
        response: HttpResponse,
        headers: Headers,
        sink: StreamSink,
        pause: Duration?,
    ): Exchange {
        val refusal = sink.open(response.status.value, headers)
        if (refusal != null) return Exchange.Failed(refusal)
        val ended = pumped(response, sink, pause)
        val answered = Exchange.Answered(status = response.status.value, headers = headers, content = ByteString())
        return ended?.let { found -> Exchange.Failed(found) } ?: answered
    }

    private suspend fun pumped(response: HttpResponse, sink: StreamSink, pause: Duration?): CallFailure? {
        val body = ResponseBody.of(response, pause)
        val context = currentCoroutineContext()
        val decoder = Job(context.job)
        try {
            val channel = codings.channelOf(response, body.channel, context + decoder)
            return handed(channel, sink) ?: body.cutOf(channel) ?: sink.finish()
        } finally {
            decoder.cancel()
        }
    }

    private suspend fun handed(channel: ByteReadChannel, sink: StreamSink): CallFailure? {
        val chunk = ByteArray(CHUNK)
        var failure: CallFailure? = null
        var count = channel.readAvailable(chunk)
        while (count >= 0) {
            failure = sink.accept(ByteString(chunk, startIndex = 0, endIndex = count))
            if (failure != null) break
            count = channel.readAvailable(chunk)
        }
        return failure
    }

    private suspend fun answered(response: HttpResponse, headers: Headers, pause: Duration?): Exchange {
        val limit = settings.maxResponseBytes
        val body = ResponseBody.of(response, pause)
        val content = body.channel.readBuffer(limit + 1).readByteArray()
        val tooLarge = CallFailure.TooLarge(limit).takeIf { content.size > limit }
        val refusal = tooLarge ?: body.cutOf(body.channel) ?: return decoded(response, headers, content)
        return Exchange.Failed(refusal)
    }

    private fun decoded(response: HttpResponse, headers: Headers, content: ByteArray): Exchange {
        val limit = settings.maxResponseBytes
        val status = response.status.value
        return when (val decoded = codings.decoded(response = response, content = ByteString(content), limit = limit)) {
            is Outcome.Success -> Exchange.Answered(status = status, headers = headers, content = decoded.value)
            is Outcome.Failure -> Exchange.Failed(decoded.failure)
        }
    }

    private data class Delivery(
        val trip: RoundTrip,
        val declared: Call,
        val limits: Timeout,
        val carriage: Carriage,
    ) {
        val sink: StreamSink? get() = carriage.sink

        val dial: ChannelDial? get() = carriage.dial
    }

    private data class Hop(val outgoing: Outgoing, val status: Int, val isSameOrigin: Boolean)
}
