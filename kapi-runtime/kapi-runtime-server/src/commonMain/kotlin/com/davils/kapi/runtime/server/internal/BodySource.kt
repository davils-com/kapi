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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.server.ServerLimits
import io.ktor.utils.io.ByteReadChannel
import kotlinx.io.bytestring.ByteString
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration

private const val CHUNK: Int = 16_384

internal class BodySource(
    private val open: suspend () -> ByteReadChannel,
    private val declaredLength: Long?,
    val isPresent: Boolean,
    private val coding: BodyCoding,
    private val limits: ServerLimits,
    departure: Departure = Departure(),
    coded: ByteString? = null,
) {
    var coded: ByteString? = coded
        private set

    private val taken = AtomicBoolean(false)

    private val pace = BodyPace(limits, departure)

    val waited: Duration get() = pace.waited

    val contentLength: Long? get() = declaredLength.takeIf { coding == BodyCoding.Identity }

    suspend fun bytes(limit: Long): BodyRead<ByteString> {
        take()
        if (coding == BodyCoding.Identity) return identity(limit)
        return inflated(limit)
    }

    suspend fun stream(limit: Long, consume: suspend (ByteString) -> Unit): BodyRead<Long> {
        take()
        if (coding != BodyCoding.Identity) return streamInflated(limit, consume)
        return streamIdentity(limit, consume)
    }

    private suspend fun streamInflated(limit: Long, consume: suspend (ByteString) -> Unit): BodyRead<Long> {
        val refusal = BodyRefusal.TooLarge.takeIf { (declaredLength ?: 0L) > limits.maxRequestBytes }
        val found = (coding as? BodyCoding.Coded)?.takeIf { refusal == null }
            ?: return BodyRead.Refused(refusal ?: BodyRefusal.UnsupportedEncoding)
        val inflating = InflatingBody(body = WireBody(open(), declaredLength, pace), maxBytes = limits.maxRequestBytes)
        return inflating.read(
            coding = found.coding,
            limit = minOf(a = limit, b = limits.maxDecompressedBytes),
            consume = consume,
        )
    }

    private suspend fun streamIdentity(limit: Long, consume: suspend (ByteString) -> Unit): BodyRead<Long> {
        val isDeclaredTooLarge = (declaredLength ?: 0L) > limit
        if (isDeclaredTooLarge) return BodyRead.Refused(BodyRefusal.TooLarge)
        val body = WireBody(open(), declaredLength, pace)
        val buffer = ByteArray(CHUNK)
        var total = 0L
        var count = body.read(buffer)
        while (count >= 0 && total + count <= limit) {
            total += count
            consume(ByteString(data = buffer, startIndex = 0, endIndex = count))
            count = body.read(buffer)
        }
        val refusal = refusalOf(body = body, isTooLarge = count >= 0)
        return refusal ?: BodyRead.Read(total)
    }

    private suspend fun identity(limit: Long): BodyRead<ByteString> {
        val isDeclaredTooLarge = (declaredLength ?: 0L) > limit
        if (isDeclaredTooLarge) return BodyRead.Refused(BodyRefusal.TooLarge)
        val body = WireBody(open(), declaredLength, pace)
        val content = body.read(limit + 1)
        val refusal = refusalOf(body = body, isTooLarge = content.size > limit)
        return refusal ?: BodyRead.Read(ByteString(content))
    }

    private fun refusalOf(body: WireBody, isTooLarge: Boolean): BodyRead.Refused? {
        val refusal = BodyRefusal.TooLarge.takeIf { isTooLarge } ?: body.refusal
        return refusal?.let { found -> BodyRead.Refused(found) }
    }

    private suspend fun inflated(limit: Long): BodyRead<ByteString> {
        val found = coding as? BodyCoding.Coded ?: return BodyRead.Refused(BodyRefusal.UnsupportedEncoding)
        return when (val compressed = identity(limits.maxRequestBytes)) {
            is BodyRead.Refused -> compressed
            is BodyRead.Read -> inflated(found, compressed.value, limit)
        }
    }

    private fun inflated(coding: BodyCoding.Coded, compressed: ByteString, limit: Long): BodyRead<ByteString> {
        coded = compressed
        return coding.inflate(compressed, minOf(a = limit, b = limits.maxDecompressedBytes))
    }

    private fun take() {
        check(taken.compareAndSet(expectedValue = false, newValue = true)) { "The body of a request is read once" }
    }

    companion object {
        fun buffered(content: ByteString, limits: ServerLimits, coded: ByteString? = null): BodySource = BodySource(
            open = { ByteReadChannel(content.toByteArray()) },
            declaredLength = content.size.toLong(),
            isPresent = content.size > 0,
            coding = BodyCoding.Identity,
            limits = limits,
            coded = coded,
        )
    }
}
