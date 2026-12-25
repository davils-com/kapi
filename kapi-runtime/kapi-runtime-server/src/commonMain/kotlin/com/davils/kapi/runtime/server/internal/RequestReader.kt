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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.codec.form.FormFailure
import com.davils.kapi.runtime.core.codec.form.FormUrlEncoding
import com.davils.kapi.runtime.core.codec.form.formLimits
import com.davils.kapi.runtime.core.destination.IpAddress
import com.davils.kapi.runtime.core.problem.ProblemViolation
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.core.response.headersOf
import com.davils.kapi.runtime.server.PeerAttributes
import com.davils.kapi.runtime.server.ServerLimits
import com.davils.kapi.runtime.server.ServerSettings
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.request.Peer
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.outcome.Outcome
import io.ktor.http.Headers
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.origin
import io.ktor.server.request.httpMethod
import io.ktor.server.request.receiveChannel
import io.ktor.server.request.uri

private const val QUERY: String = "query"

private const val HOST: String = "host"

private const val FORWARDED_FOR: String = "x-forwarded-for"

private const val CONTENT_LENGTH: String = "content-length"

private const val TRANSFER_ENCODING: String = "transfer-encoding"

private const val CONTENT_TYPE: String = "content-type"

private const val CONTENT_ENCODING: String = "content-encoding"

internal class RequestReader(
    private val context: ServerContext,
    settings: ServerSettings,
    credentialHeaders: Set<String>,
) {
    private val limits: ServerLimits = context.limits

    private val clients: ClientAddresses = ClientAddresses(settings.trustedProxies)

    private val sensitiveHeaders: Set<String> = settings.sensitiveHeaders + credentialHeaders

    fun refusalOf(call: ApplicationCall): RequestRead.Refused? = headersRefusal(call) ?: lengthRefusal(rawQueryOf(call))

    fun refuses(call: ApplicationCall): Boolean = refusalOf(call) != null || queryOf(call) is Outcome.Failure

    fun fieldsOf(call: ApplicationCall): com.davils.kapi.runtime.core.response.Headers =
        headersOf(entriesOf(call), sensitiveHeaders)

    fun read(call: ApplicationCall, operation: String, route: PathRoute): RequestRead {
        val uri = call.request.uri
        val rawQuery = rawQueryOf(call)
        val path = route.valuesOf(call)
        val refusal = refusalOf(call) ?: pathRefusal(path)
        if (refusal != null) return refusal
        return when (val decoded = queryOf(call)) {
            is Outcome.Failure -> {
                val reply = context.problems.invalid(listOf(violationOf(decoded.failure)))
                RequestRead.Refused(reply = reply, code = ServerCodes.INVALID, violations = 1)
            }

            is Outcome.Success -> {
                RequestRead.Read(
                    Request(
                        line = RequestLine(
                            operation = operation,
                            method = call.request.httpMethod.value,
                            scheme = schemeOf(call),
                            authority = authorityOf(hostOf(call), targetOf(call)),
                            path = uri.substringBefore('?'),
                            rawQuery = rawQuery,
                        ),
                        pathValues = path,
                        query = decoded.value,
                        headers = fieldsOf(call),
                        peer = peerOf(call),
                        principal = null,
                        body = bodyOf(call),
                        context = context,
                        state = RequestState(),
                    ),
                )
            }
        }
    }

    private fun queryOf(call: ApplicationCall): Outcome<List<Pair<String, String>>, FormFailure> =
        FormUrlEncoding.decode(rawQueryOf(call).orEmpty(), queryLimits())

    private fun rawQueryOf(call: ApplicationCall): String? {
        val uri = call.request.uri
        return uri.substringAfter('?', missingDelimiterValue = "").takeIf { '?' in uri }
    }

    private fun headersRefusal(call: ApplicationCall): RequestRead.Refused? {
        val entries = entriesOf(call).entries
        val count = entries.sumOf { [_, values] -> values.size }
        val bytes = entries.sumOf { [name, values] -> values.sumOf { value -> name.length + value.length } }
        val isTooLarge = count > limits.maxHeaders || bytes > limits.maxHeaderBytes
        val refusal = refusal(HttpStatus.REQUEST_HEADER_FIELDS_TOO_LARGE, ServerCodes.HEADERS_TOO_LARGE)
        return refusal.takeIf { isTooLarge }
    }

    private fun lengthRefusal(rawQuery: String?): RequestRead.Refused? {
        val isTooLong = rawQuery.orEmpty().length > limits.maxQueryLength
        return refusal(HttpStatus.URI_TOO_LONG, ServerCodes.URI_TOO_LONG).takeIf { isTooLong }
    }

    private fun refusal(status: Int, code: String): RequestRead.Refused =
        RequestRead.Refused(context.problems.problem(status, code), code)

    private fun violationOf(failure: FormFailure): ProblemViolation {
        val message = "has more than ${limits.maxQueryParameters} fields".takeIf {
            failure == FormFailure.TooManyFields
        }
        return ProblemViolation(
            path = QUERY,
            code = ServerCodes.MALFORMED,
            message = message ?: "is no percent-encoded UTF-8",
        )
    }

    private fun queryLimits() = formLimits {
        maxLength = limits.maxQueryLength
        maxFields = limits.maxQueryParameters
        maxFieldLength = limits.maxQueryLength
    }

    private fun entriesOf(call: ApplicationCall): Map<String, List<String>> {
        val headers = call.request.headers
        val names = headers.names().distinctBy(String::lowercase)
        return names.associateWith { name -> headers.getAll(name).orEmpty() }
    }

    private fun pathRefusal(path: PathValues): RequestRead.Refused? {
        val violations = path.violations.ifEmpty { return null }
        val reply = context.problems.invalid(violations)
        return RequestRead.Refused(reply = reply, code = ServerCodes.INVALID, violations = violations.size)
    }

    private fun schemeOf(call: ApplicationCall): String {
        val origin = call.request.origin
        return origin.scheme.lowercase()
    }

    private fun hostOf(call: ApplicationCall): String? = call.request.headers[HOST] ?: multiplexedAuthorityOf(call)

    private fun targetOf(call: ApplicationCall): Target {
        val origin = call.request.origin
        return Target(
            version = origin.version,
            scheme = schemeOf(call),
            host = origin.serverHost,
            port = origin.serverPort,
        )
    }

    fun peerOf(call: ApplicationCall): Peer {
        val address = IpAddress.parseOrNull(call.request.local.remoteAddress)
        val forwarded = call.request.headers
            .getAll(FORWARDED_FOR)
            .orEmpty()
        val verified = call.attributes.getOrNull(PeerAttributes.clientAddress)
        return Peer(
            address = address,
            certificates = call.attributes.getOrNull(PeerAttributes.certificates).orEmpty(),
            identity = call.attributes.getOrNull(PeerAttributes.identity),
            clientAddress = verified ?: clients.of(address, forwarded),
        )
    }

    private fun bodyOf(call: ApplicationCall): BodySource {
        val headers = call.request.headers
        val declared = headers[CONTENT_LENGTH]?.run { trim().toLongOrNull() }
        val encodings = headers.getAll(CONTENT_ENCODING).orEmpty()
        val coding = BodyCoding.of(encodings.joinToString(","))
        return BodySource(
            open = { call.receiveChannel() },
            declaredLength = declared,
            isPresent = isBodyPresent(declared, headers),
            coding = coding,
            limits = limits,
            departure = Departure.of(call),
        )
    }

    private fun isBodyPresent(declared: Long?, headers: Headers): Boolean {
        val isUndeclared = declared == null && (headers[TRANSFER_ENCODING] != null || headers[CONTENT_TYPE] != null)
        return isUndeclared || (declared ?: 0L) > 0L
    }
}
