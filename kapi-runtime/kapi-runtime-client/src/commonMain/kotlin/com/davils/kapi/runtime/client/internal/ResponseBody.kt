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

import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.core.response.HttpStatus
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.request
import io.ktor.http.HttpMethod
import io.ktor.http.contentLength
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.CountedByteReadChannel
import io.ktor.utils.io.counted
import kotlinx.io.EOFException
import kotlin.time.Duration

private const val CUT: String = "The body ended before all of it arrived"

private const val FIRST_FINAL: Int = 200

private val bodiless: Set<Int> = setOf(HttpStatus.NO_CONTENT, HttpStatus.NOT_MODIFIED)

internal class ResponseBody private constructor(
    private val counted: CountedByteReadChannel,
    private val declaredLength: Long,
) {
    val channel: ByteReadChannel get() = counted

    val failure: Throwable?
        get() = counted.closedCause ?: EOFException(CUT).takeIf { counted.totalBytesRead < declaredLength }

    fun cutOf(decoded: ByteReadChannel): CallFailure? {
        val cause = failure ?: decoded.closedCause
        return cause?.let { found -> BreakReason.of(found) }
    }

    companion object {
        suspend fun of(response: HttpResponse, pause: Duration? = null): ResponseBody {
            val raw = response.bodyAsChannel()
            val channel = pause?.let { limit -> PacedChannel(source = raw, limit = limit) } ?: raw
            return ResponseBody(counted = channel.counted(), declaredLength = declaredLengthOf(response))
        }

        fun isBodiless(response: HttpResponse): Boolean {
            val status = response.status.value
            return response.request.method == HttpMethod.Head || status < FIRST_FINAL || status in bodiless
        }

        private fun declaredLengthOf(response: HttpResponse): Long {
            val declared = response.contentLength().takeIf { isWireLengthKnown() && !isBodiless(response) }
            return declared ?: 0L
        }
    }
}
