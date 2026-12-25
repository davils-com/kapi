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

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class PendingRequests<R : Any>(private val most: Int, private val inbox: Inbox<R>) {
    private val lock: Mutex = Mutex()

    private val waiting: MutableMap<String, PendingRequest<R>> = mutableMapOf()

    private val expired: MutableMap<String, PendingRequest<R>> = mutableMapOf()

    private var isEnded: Boolean = false

    suspend fun register(request: PendingRequest<R>): Boolean = lock.withLock {
        val isFree = !isEnded && request.id !in waiting && waiting.size < most
        if (isFree) {
            expired.remove(request.id)
            waiting[request.id] = request
            inbox.awaiting(waiting.size)
        }
        isFree
    }

    suspend fun release(request: PendingRequest<R>) {
        lock.withLock { expire(request) }
    }

    suspend fun settle(id: String, message: R): Boolean = lock.withLock {
        val pending = waiting.remove(id)
        if (pending != null) {
            inbox.awaiting(waiting.size)
            pending.settle(message)
        }
        pending != null || expired.remove(id) != null
    }

    suspend fun end() {
        val left = lock.withLock {
            isEnded = true
            val all = waiting.values.toList()
            waiting.clear()
            inbox.awaiting(0)
            all
        }
        left.forEach { request -> request.settle(null) }
    }

    private fun expire(request: PendingRequest<R>) {
        if (waiting[request.id] !== request) return
        waiting.remove(request.id)
        inbox.awaiting(waiting.size)
        if (expired.size >= most) expired.remove(expired.keys.first())
        expired[request.id] = request
    }
}
