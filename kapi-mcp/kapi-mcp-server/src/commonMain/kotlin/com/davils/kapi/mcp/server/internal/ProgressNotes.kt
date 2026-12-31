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

import com.davils.kapi.mcp.core.call.ProgressSink
import com.davils.kapi.mcp.protocol.core.MetaKeys
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.server.ClientLine
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

internal class ProgressNotes(private val client: ClientLine, private val token: JsonPrimitive) : ProgressSink {
    private val lock = Mutex()

    private var last: Double = Double.NEGATIVE_INFINITY

    override suspend fun report(done: Double, total: Double?, message: String?) {
        lock.withLock {
            val isFurther = done > last && done.isFinite()
            if (!isFurther) return
            last = done
            client.notify(MethodNames.PROGRESS, noteOf(done, total?.takeIf(Double::isFinite), message))
        }
    }

    private fun noteOf(done: Double, total: Double?, message: String?): JsonObject = buildJsonObject {
        put(MetaKeys.PROGRESS, token)
        put("progress", JsonPrimitive(done))
        total?.let { most -> put("total", JsonPrimitive(most)) }
        message?.let { text -> put("message", JsonPrimitive(text)) }
    }
}
