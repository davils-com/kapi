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

import com.davils.kapi.runtime.client.ClientSettings
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.core.coding.CodingEncoder
import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.decoded
import com.davils.kapi.runtime.core.coding.encoded
import com.davils.kompress.core.CompressionFailure
import com.davils.kompress.core.DecompressionLimits
import com.davils.kore.core.outcome.Outcome
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.OutgoingContent
import io.ktor.util.toMap
import io.ktor.utils.io.ByteReadChannel
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.isNotEmpty
import kotlin.coroutines.CoroutineContext

private const val SEPARATOR: String = ", "

private const val IDENTITY: String = "identity"

internal class ClientCodings(private val settings: ClientSettings) {
    private val streamLimits: DecompressionLimits =
        DecompressionLimits(maximumOutputBytes = DecompressionLimits.HARD_MAXIMUM_OUTPUT_BYTES)

    fun accepted(outgoing: Outgoing, isStreamed: Boolean): String? {
        val isOwn = outgoing.headers.any { entry -> entry.name.equals(HttpHeaders.AcceptEncoding, ignoreCase = true) }
        val isOffered = settings.contentCodings.isNotEmpty() && !isOwn && outgoing.upgrade == null
        val isPart = outgoing.headers.any { entry -> entry.name.equals(HttpHeaders.Range, ignoreCase = true) }
        val tokens = settings.contentCodings.joinToString(SEPARATOR, transform = ContentCoding::token)
        return (IDENTITY.takeIf { isStreamed || isPart } ?: tokens).takeIf { isOffered }
    }

    fun requestCodingOf(outgoing: Outgoing): String? {
        val isCoded = outgoing.body != null && outgoing.upload == null
        return settings.requestCoding?.token.takeIf { isCoded }
    }

    fun bodyContentOf(content: ByteString, contentType: String): OutgoingContent {
        val type = ContentType.parse(contentType)
        val coded = settings.requestCoding?.encoded(content) ?: content
        return ByteArrayContent(coded.toByteArray(), type)
    }

    fun decoded(response: HttpResponse, content: ByteString, limit: Long): Outcome<ByteString, CallFailure> {
        val coding = codingOf(response).takeIf { content.isNotEmpty() } ?: return Outcome.Success(content)
        return when (val decoded = coding.decoded(content = content, maxBytes = limit)) {
            is Outcome.Success -> decoded
            is Outcome.Failure -> Outcome.Failure(refused(coding, decoded.failure, limit))
        }
    }

    suspend fun channelOf(
        response: HttpResponse,
        channel: ByteReadChannel,
        context: CoroutineContext,
    ): ByteReadChannel {
        val coding = codingOf(response)?.takeIf { channel.awaitContent() } ?: return channel
        val encoder = CodingEncoder(coding = coding, limits = streamLimits)
        return encoder.decode(channel, context)
    }

    fun headersOf(response: HttpResponse): Map<String, List<String>> {
        val headers = response.headers.toMap()
        if (codingOf(response) == null) return headers
        return headers.filterKeys { name -> !name.equals(HttpHeaders.ContentLength, ignoreCase = true) }
    }

    private fun refused(coding: ContentCoding, failure: CompressionFailure, limit: Long): CallFailure {
        if (failure == CompressionFailure.LimitExceeded) return CallFailure.TooLarge(limit)
        return CallFailure.Encoding(coding = coding.token, reason = failure.name)
    }

    private fun codingOf(response: HttpResponse): ContentCoding? {
        val isWhole = !ResponseBody.isBodiless(response) && response.status != HttpStatusCode.PartialContent
        val lines = response.headers.getAll(HttpHeaders.ContentEncoding)?.takeIf { isWhole } ?: return null
        val coding = ContentCoding.of(lines.joinToString(SEPARATOR))
        return coding?.takeIf { found -> found in settings.contentCodings }
    }
}
