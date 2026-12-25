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

package com.davils.kapi.runtime.client.oauth.internal

import com.davils.kore.core.failure.attempted
import com.davils.kore.core.failure.isolated
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration

internal class Attendance {
    private val waiting: MutableStateFlow<Int> = MutableStateFlow(0)

    private val step: MutableStateFlow<Job?> = MutableStateFlow(null)

    private val abandoned: MutableStateFlow<Boolean> = MutableStateFlow(false)

    suspend fun <T> attended(wait: suspend () -> T): T {
        val context = currentCoroutineContext()
        waiting.updateAndGet { count -> count + 1 }
        abandoned.value = false
        try {
            return wait()
        } finally {
            val left = waiting.updateAndGet { count -> count - 1 }
            if (left == 0 && isGivenUp(context)) abandon()
        }
    }

    suspend fun <T : Any> interactive(most: Duration, block: suspend () -> T?): T? = supervisorScope {
        val running = async { withTimeoutOrNull(most) { block() } }
        step.value = running
        if (abandoned.value) running.cancel()
        attempted { running.await() }.getOrNull()
    }

    private fun abandon() {
        abandoned.value = true
        step.value?.cancel()
    }

    private fun isGivenUp(context: CoroutineContext): Boolean {
        val cancellation = isolated { context.ensureActive() }.exceptionOrNull()
        val causes = generateSequence(cancellation) { failure -> failure.cause }
        val isTimedOut = causes.take(MOST_CAUSES).any { failure -> failure is TimeoutCancellationException }
        return cancellation != null && !isTimedOut
    }

    private companion object {
        const val MOST_CAUSES: Int = 16
    }
}
