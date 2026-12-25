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

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.time.Duration

internal class HeadWait(private val limit: Duration) {
    private var isOver: Boolean = false

    suspend fun <T> within(block: suspend (arrived: () -> Unit) -> T): T = try {
        coroutineScope {
            val scope = this
            val watch = launch {
                delay(limit)
                isOver = true
                scope.cancel()
            }
            block { watch.cancel() }
        }
    } catch (failure: IllegalStateException) {
        if (failure is CancellationException) currentCoroutineContext().ensureActive()
        throw SilenceTimeoutException().takeIf { isOver && failure is CancellationException } ?: failure
    }
}
