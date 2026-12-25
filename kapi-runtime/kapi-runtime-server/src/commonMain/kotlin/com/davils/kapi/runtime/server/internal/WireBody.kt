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

import com.davils.kore.core.failure.attempted
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.availableForRead
import io.ktor.utils.io.readAvailable
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.readByteArray

private const val END: Int = -1

private const val CHUNK: Int = 16_384

private const val STOPPED: String = "The server stopped reading the body of the request"

internal class WireBody(
    private val channel: ByteReadChannel,
    private val declaredLength: Long?,
    private val pace: BodyPace,
) {
    private var received: Long = 0L

    private var isBroken: Boolean = false

    private val isCut: Boolean get() = isBroken || channel.closedCause != null || received < (declaredLength ?: 0L)

    val refusal: BodyRefusal? get() = pace.refusal ?: BodyRefusal.Incomplete.takeIf { isCut }

    suspend fun read(into: ByteArray, most: Int = into.size): Int {
        val arrived = attempted { arrived(into, most) }
        isBroken = isBroken || arrived.isFailure
        val count = arrived.getOrDefault(END)
        received += count.coerceAtLeast(0)
        return count
    }

    suspend fun read(limit: Long): ByteArray {
        val buffer = ByteArray(CHUNK)
        var count = 0
        return Buffer().use { content ->
            while (count >= 0 && content.size < limit) {
                count = read(into = buffer, most = minOf(a = limit - content.size, b = CHUNK.toLong()).toInt())
                if (count > 0) content.write(source = buffer, startIndex = 0, endIndex = count)
            }
            content.readByteArray()
        }
    }

    private suspend fun arrived(into: ByteArray, most: Int): Int {
        val isWaiting = !channel.isClosedForRead && channel.availableForRead == 0
        if (isWaiting) pace.awaited { channel.awaitContent() }
        if (pace.refusal != null) {
            channel.cancel(IOException(STOPPED))
            return END
        }
        val count = channel.readAvailable(buffer = into, offset = 0, length = most)
        pace.received(count.coerceAtLeast(0))
        return count
    }
}
