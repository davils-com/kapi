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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.coding.ContentCoding
import com.davils.kapi.runtime.core.coding.decodedInPieces
import com.davils.kompress.core.ByteInput
import com.davils.kompress.core.CompressionFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.io.bytestring.ByteString

private const val CHUNK: Int = 16_384

private const val END: Int = -1

internal class InflatingBody(private val body: WireBody, private val maxBytes: Long) {
    private var received: Long = 0L

    private var isEnded: Boolean = false

    suspend fun read(coding: ContentCoding, limit: Long, consume: suspend (ByteString) -> Unit): BodyRead<Long> {
        val decoded = coding.decodedInPieces(
            input = ByteInput(::coded),
            maxBytes = limit.coerceAtLeast(1L),
            consume = consume,
        )
        val refused = wireRefusal()?.let { found -> BodyRead.Refused(found) }
        return refused ?: readOf(decoded, limit)
    }

    private suspend fun coded(into: ByteArray, offset: Int, length: Int): Int {
        val buffer = ByteArray(minOf(a = length, b = CHUNK))
        val count = body.read(buffer)
        received += count.coerceAtLeast(0)
        isEnded = count < 0 || received > maxBytes
        if (isEnded) return END
        buffer.copyInto(destination = into, destinationOffset = offset, startIndex = 0, endIndex = count)
        return count
    }

    private fun wireRefusal(): BodyRefusal? {
        val refusal = BodyRefusal.TooLarge.takeIf { received > maxBytes }
        return refusal ?: body.refusal.takeIf { isEnded }
    }

    private fun readOf(decoded: Outcome<Long, CompressionFailure>, limit: Long): BodyRead<Long> = when (decoded) {
        is Outcome.Failure -> BodyRead.Refused(refusalOf(decoded.failure))
        is Outcome.Success -> readWithin(size = decoded.value, limit = limit)
    }

    private fun readWithin(size: Long, limit: Long): BodyRead<Long> {
        if (size > limit) return BodyRead.Refused(BodyRefusal.TooLarge)
        return BodyRead.Read(size)
    }
}
