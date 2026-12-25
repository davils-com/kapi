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

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val GRACE: Duration = 1.seconds

internal class StreamWatch(private val departure: Departure, private val longest: Duration) {
    suspend fun watching(sink: ReplySink, write: suspend () -> Unit) {
        coroutineScope {
            val idle = launch {
                sink.awaitIdle(longest)
                throw StreamEndedException(StreamEnd.Idle)
            }
            val left = launch {
                departure.awaited()
                sink.awaitIdle(GRACE)
                throw StreamEndedException(StreamEnd.Left)
            }
            write()
            idle.cancel()
            left.cancel()
        }
    }
}
