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

import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.codec.multipart.Boundary
import com.davils.kapi.runtime.core.codec.multipart.MultipartFormData
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.request.Request
import kotlinx.io.bytestring.ByteString
import kotlinx.serialization.DeserializationStrategy

private const val BODY: String = "body"

private const val ACCEPT_ENCODING: String = "Accept-Encoding"

private val forms: MediaRange = MediaRange.of(MediaType.FormUrlEncoded)

internal class BodyReader(private val request: Request, private val findings: InputFindings) {
    private val context = request.context

    suspend fun <T : Any> decoded(
        deserializer: DeserializationStrategy<T>,
        isRequired: Boolean,
        mediaTypes: List<MediaRange>,
    ): Decoding<T>? {
        val form = request.contentType?.takeIf { type -> forms.matches(type) && isAny(mediaTypes, type) }
        val type = (form ?: typed(isRequired, mediaTypes))?.takeIf(::isDecodable) ?: return null
        val limit = minOf(a = context.limits.maxRequestBytes, b = context.codecs.maxContentBytes.toLong())
        val content = content(isRequired = isRequired, limit = limit, isForm = form != null)
        return content?.let { bytes -> decoded(deserializer, bytes, type) }
    }

    fun typed(isRequired: Boolean, mediaTypes: List<MediaRange>): MediaType? {
        if (!request.hasBody) return findings.absent(BODY, isRequired)
        val type = request.contentType?.takeIf { found -> isAny(mediaTypes, found) }
        return type ?: unsupported()
    }

    fun boundaryOf(isRequired: Boolean): Boundary? {
        val type = typed(isRequired, listOf(MediaRange.of(MediaType.MultipartFormData))) ?: return null
        return MultipartFormData.boundaryOf(type) ?: findings.violated(BODY)
    }

    suspend fun content(isRequired: Boolean, limit: Long, isForm: Boolean = false): ByteString? =
        when (val read = request.body.bytes(limit)) {
            is BodyRead.Refused -> refused(read.refusal)
            is BodyRead.Read -> given(read.value, isRequired, isForm)
        }

    fun <T> refused(status: Int): T? {
        if (status == HttpStatus.CONTENT_TOO_LARGE) return findings.refuse(status, ServerCodes.TOO_LARGE)
        return findings.violated(BODY)
    }

    private fun given(content: ByteString, isRequired: Boolean, isForm: Boolean): ByteString? =
        content.takeIf { isForm || content.size > 0 } ?: findings.absent(BODY, isRequired)

    private fun <T> decoded(
        deserializer: DeserializationStrategy<T>,
        content: ByteString,
        type: MediaType,
    ): Decoding<T>? {
        val decoding = context.codecs.decode(deserializer, content, type)
        val isFailed = decoding is Decoding.Failed
        val isTooLarge = isFailed && FormRefusals.isTooLarge(content, type, context.codecs.formLimits)
        return decoding.takeUnless { isTooLarge } ?: refused(BodyRefusal.TooLarge)
    }

    private fun isAny(mediaTypes: List<MediaRange>, type: MediaType): Boolean =
        mediaTypes.any { range -> range.matches(type) }

    private fun isDecodable(type: MediaType): Boolean {
        val isCovered = context.codecs.codecFor(type) != null
        if (!isCovered) unsupported()
        return isCovered
    }

    private fun unsupported(): MediaType? =
        findings.refuse(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ServerCodes.UNSUPPORTED_MEDIA_TYPE)

    private fun <T> refused(found: BodyRefusal): T? {
        val isEncoding = found == BodyRefusal.UnsupportedEncoding
        val headers = listOf(ACCEPT_ENCODING to BodyCoding.accepted).takeIf { isEncoding }
        return findings.refuse(found.status, found.code, headers.orEmpty())
    }
}
