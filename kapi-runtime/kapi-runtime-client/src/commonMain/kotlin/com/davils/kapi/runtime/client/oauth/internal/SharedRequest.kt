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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.CoroutineContext

internal class SharedRequest<T : Any>(private val scope: CoroutineScope) {
    private val lock: Mutex = Mutex()

    private var last: Flight<T>? = null

    suspend fun join(request: suspend (Attendance) -> T?): T? {
        val context = currentCoroutineContext().minusKey(Job)
        val flight = lock.withLock {
            val running = last?.takeIf { found -> found.isActive }
            running ?: started(context, request).also { found -> last = found }
        }
        return flight.joined()
    }

    private fun started(context: CoroutineContext, request: suspend (Attendance) -> T?): Flight<T> {
        val attendance = Attendance()
        val result = scope.async(context) { attempted { request(attendance) }.getOrNull() }
        return Flight(result, attendance)
    }

    private class Flight<T : Any>(private val result: Deferred<T?>, private val attendance: Attendance) {
        val isActive: Boolean get() = result.isActive

        suspend fun joined(): T? = attendance.attended { attempted { result.await() }.getOrNull() }
    }
}
