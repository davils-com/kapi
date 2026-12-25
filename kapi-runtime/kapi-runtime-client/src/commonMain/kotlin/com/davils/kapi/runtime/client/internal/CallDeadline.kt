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

import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal class CallDeadline private constructor(private val end: TimeMark?) : AbstractCoroutineContextElement(Key) {
    private val left: Duration? get() = end?.let { mark -> -mark.elapsedNow() }

    internal companion object Key : CoroutineContext.Key<CallDeadline> {
        fun after(limit: Duration?, timeSource: TimeSource): CallDeadline =
            CallDeadline(limit?.let { found -> timeSource.markNow() + found })

        suspend fun left(): Duration? {
            val deadline = currentCoroutineContext()[Key]
            return deadline?.left?.coerceAtLeast(Duration.ZERO)
        }
    }
}
