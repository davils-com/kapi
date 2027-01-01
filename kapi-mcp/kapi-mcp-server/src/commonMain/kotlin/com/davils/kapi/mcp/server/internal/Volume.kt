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

import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.json.LogJson
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.map
import kotlinx.serialization.json.JsonObject
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class Volume(first: LogLevel?) {
    private val current: AtomicReference<LogLevel?> = AtomicReference(first)

    val level: LogLevel? get() = current.load()

    val handlers: Map<String, Handler> = mapOf(MethodNames.SET_LOG_LEVEL to Handler(::set))

    private fun set(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        LogJson.levelIn(inquiry.params).map { wanted ->
            current.store(wanted)
            JsonObject(emptyMap())
        }
}
