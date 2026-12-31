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

package com.davils.kapi.mcp.protocol.client.internal

import com.davils.kapi.mcp.protocol.client.AskFailure
import com.davils.kapi.mcp.protocol.client.Outlet
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object Handshakes {
    private val recent: Set<Int> =
        setOf(ErrorCodes.HEADER_MISMATCH, ErrorCodes.MISSING_CAPABILITY, ErrorCodes.UNSUPPORTED_VERSION)

    fun <F : Any> isDue(failure: AskFailure<F>, outlet: Outlet<F>): Boolean = when (failure) {
        is AskFailure.Refused -> failure.failure.code !in recent || isNamedBy(failure.failure)
        is AskFailure.Undelivered -> outlet.isHandshakeLikely(failure.cause)
        AskFailure.TimedOut -> outlet.isHandshakeLikely(null)
        AskFailure.Unusable -> true
        AskFailure.Closed -> false
    }

    private fun isNamedBy(failure: ProtocolFailure): Boolean {
        val supported = (failure.data as? JsonObject)?.get("supported") as? JsonArray
        val versions = supported.orEmpty().filterIsInstance<JsonPrimitive>()
        return versions.any { version -> version.content in ProtocolVersions.handshakes }
    }
}
