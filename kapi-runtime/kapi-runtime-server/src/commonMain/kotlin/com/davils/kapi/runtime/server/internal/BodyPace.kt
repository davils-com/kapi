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

import com.davils.kapi.runtime.server.ServerLimits
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private val DEPARTURE_CHECK: Duration = 1.seconds

internal class BodyPace(limits: ServerLimits, private val departure: Departure = Departure()) {
    private val longest: Duration = limits.maxBodyStall

    private val rate: Double = limits.minBodyRate.toDouble()

    private var patience: Duration = longest

    var waited: Duration = Duration.ZERO
        private set

    var refusal: BodyRefusal? = null
        private set

    suspend fun awaited(content: suspend () -> Boolean) {
        val started = TimeSource.Monotonic.markNow()
        var hasContent: Boolean? = null
        try {
            while (hasContent == null && refusal == null) {
                val rest = patience - started.elapsedNow()
                hasContent = withTimeoutOrNull(minOf(a = rest, b = DEPARTURE_CHECK)) { content() }
                if (hasContent == null) refusal = refusalAfter(started.elapsedNow())
            }
        } finally {
            val pause = started.elapsedNow()
            waited += pause
            patience -= pause
        }
    }

    fun received(bytes: Int) {
        patience = minOf(a = patience + (bytes / rate).seconds, b = longest)
    }

    private fun refusalAfter(pause: Duration): BodyRefusal? {
        val stalled = BodyRefusal.TooSlow.takeIf { pause >= patience }
        return BodyRefusal.Incomplete.takeIf { departure.hasLeft } ?: stalled
    }
}
