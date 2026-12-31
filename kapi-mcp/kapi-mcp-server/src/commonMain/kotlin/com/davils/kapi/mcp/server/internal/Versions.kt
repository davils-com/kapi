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

import com.davils.kapi.mcp.protocol.core.MetaKeys
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.core.RequestMeta
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal class Versions(hasHandshakes: Boolean) {
    private val supported: List<String> =
        listOf(ProtocolVersions.STATELESS) + ProtocolVersions.handshakes.takeIf { hasHandshakes }.orEmpty()

    fun unsupported(requested: String): ProtocolFailure = ProtocolFailure(
        code = ErrorCodes.UNSUPPORTED_VERSION,
        message = "The version of the protocol is not supported",
        data = JsonObject(
            mapOf(
                "supported" to JsonArray(supported.map(::JsonPrimitive)),
                "requested" to JsonPrimitive(requested),
            ),
        ),
    )

    fun problemOf(meta: RequestMeta): ProtocolFailure? {
        val version = meta.version ?: return missing(MetaKeys.PROTOCOL_VERSION)
        return unsupported(version).takeIf { version != ProtocolVersions.STATELESS }
            ?: missing(MetaKeys.CLIENT_CAPABILITIES).takeIf { meta.capabilities == null }
    }

    private fun missing(member: String): ProtocolFailure = ProtocolFailure.invalidParams("_meta needs $member")
}
