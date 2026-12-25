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

import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.decoded
import com.davils.kompress.core.CompressionFailure
import com.davils.kore.core.outcome.Outcome
import kotlinx.io.bytestring.ByteString

private const val IDENTITY: String = "identity"

internal sealed interface BodyCoding {
    data object Identity : BodyCoding

    data object Unsupported : BodyCoding

    data class Coded(val coding: ContentCoding) : BodyCoding

    companion object {
        val accepted: String = ContentCoding.ACCEPTED

        fun of(header: String): BodyCoding {
            val token = header.trim().lowercase()
            if (token.isEmpty() || token == IDENTITY) return Identity
            return ContentCoding.of(token)?.let(::Coded) ?: Unsupported
        }
    }
}

internal fun BodyCoding.Coded.inflate(compressed: ByteString, limit: Long): BodyRead<ByteString> =
    when (val decoded = coding.decoded(content = compressed, maxBytes = limit.coerceAtLeast(1L))) {
        is Outcome.Success -> readWithin(decoded.value, limit)
        is Outcome.Failure -> BodyRead.Refused(refusalOf(decoded.failure))
    }

private fun readWithin(content: ByteString, limit: Long): BodyRead<ByteString> {
    if (content.size > limit) return BodyRead.Refused(BodyRefusal.TooLarge)
    return BodyRead.Read(content)
}

internal fun refusalOf(failure: CompressionFailure): BodyRefusal = when (failure) {
    CompressionFailure.LimitExceeded -> {
        BodyRefusal.TooLarge
    }

    CompressionFailure.Unsupported -> {
        BodyRefusal.UnsupportedEncoding
    }

    CompressionFailure.Corrupt,
    CompressionFailure.Truncated,
    CompressionFailure.ChecksumMismatch,
    CompressionFailure.TrailingData,
    CompressionFailure.UnsafeEntry,
    -> {
        BodyRefusal.MalformedEncoding
    }
}
