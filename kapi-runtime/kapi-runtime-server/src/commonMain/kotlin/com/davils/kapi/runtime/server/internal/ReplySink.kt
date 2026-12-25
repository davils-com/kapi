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

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kore.core.failure.attempted
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.delay
import kotlinx.io.bytestring.ByteString
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration
import kotlin.time.TimeSource

private const val PIECE: Int = 65_536

internal class ReplySink(private val channel: ByteWriteChannel, val codecs: Codecs, val heartbeat: Duration) {
    private val progress = AtomicReference(TimeSource.Monotonic.markNow())

    private val broken = AtomicBoolean(false)

    val isBroken: Boolean get() = broken.load()

    suspend fun write(content: ByteString) {
        var written = 0
        while (written < content.size) {
            val end = minOf(a = written + PIECE, b = content.size)
            piece(content.toByteArray(startIndex = written, endIndex = end))
            written = end
        }
    }

    suspend fun awaitIdle(limit: Duration) {
        var rest = limit
        while (rest.isPositive()) {
            delay(rest)
            val idle = progress.load().elapsedNow()
            rest = limit - idle
        }
    }

    fun fail(failure: Throwable) {
        channel.cancel(failure)
    }

    private suspend fun piece(bytes: ByteArray) {
        val sent = attempted {
            channel.writeFully(bytes)
            channel.flush()
        }
        if (sent.isFailure) broken.store(true)
        sent.getOrThrow()
        progress.store(TimeSource.Monotonic.markNow())
    }
}
