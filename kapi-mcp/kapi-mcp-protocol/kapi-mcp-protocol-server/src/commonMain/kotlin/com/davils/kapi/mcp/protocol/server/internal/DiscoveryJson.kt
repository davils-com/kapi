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

package com.davils.kapi.mcp.protocol.server.internal

import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.server.Introduction
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

internal object DiscoveryJson {
    private val versions: JsonArray = JsonArray(listOf(JsonPrimitive(ProtocolVersions.STATELESS)))

    fun of(introduction: Introduction): JsonObject = buildJsonObject {
        put("supportedVersions", versions)
        put("capabilities", capabilitiesOf(introduction))
        introduction.instructions?.let { text -> put("instructions", JsonPrimitive(text)) }
        put("ttlMs", JsonPrimitive(introduction.timeToLive.inWholeMilliseconds))
        put("cacheScope", JsonPrimitive("public".takeIf { introduction.isShared } ?: "private"))
    }

    private fun capabilitiesOf(introduction: Introduction): JsonObject {
        val extensions = introduction.extensions
        if (extensions.isEmpty()) return introduction.capabilities
        return JsonObject(introduction.capabilities + ("extensions" to extensions))
    }
}
