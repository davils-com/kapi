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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.call.LogEntry
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.core.call.LogSink
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.json.LogJson
import com.davils.kore.core.annotation.DavilsInternal
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch

internal class LogNotes(private val inquiry: Inquiry, val level: LogLevel, maxEntries: Int) : LogSink {
    private val left: AtomicInt = AtomicInt(maxEntries)

    override suspend fun log(entry: LogEntry) {
        val hasRoom = left.load() > 0 && left.decrementAndFetch() >= 0
        if (hasRoom) inquiry.notify(MethodNames.LOGGED, LogJson.write(entry))
    }
}
