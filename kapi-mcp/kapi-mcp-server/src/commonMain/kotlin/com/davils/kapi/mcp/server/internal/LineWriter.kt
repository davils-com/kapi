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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.Sink
import kotlinx.io.writeString

internal class LineWriter(private val sink: Sink, private val dispatcher: CoroutineDispatcher) {
    private val lock = Mutex()

    private var isBroken: Boolean = false

    suspend fun write(message: Message) {
        val line = message.toJson().toString() + "\n"
        lock.withLock {
            if (!isBroken) isBroken = attempted { withContext(dispatcher) { written(line) } }.isFailure
        }
    }

    private fun written(line: String) {
        sink.writeString(line)
        sink.flush()
    }
}
