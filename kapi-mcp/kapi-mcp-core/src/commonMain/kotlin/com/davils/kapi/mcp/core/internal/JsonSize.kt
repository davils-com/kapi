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

package com.davils.kapi.mcp.core.internal

import com.davils.kapi.mcp.core.ContributionLimits
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object JsonSize {
    val EMPTY: JsonObject = JsonObject(emptyMap())

    fun isWithinLimits(value: JsonElement): Boolean {
        var level = listOf(value)
        var nodes = 0
        var depth = 0
        while (level.isNotEmpty() && nodes <= ContributionLimits.MAX_NODES && depth <= ContributionLimits.MAX_DEPTH) {
            nodes += level.size
            depth++
            level = level.flatMap(::childrenOf)
        }
        return level.isEmpty() && nodes <= ContributionLimits.MAX_NODES && depth <= ContributionLimits.MAX_DEPTH
    }

    private fun childrenOf(value: JsonElement): Collection<JsonElement> = when (value) {
        is JsonObject -> value.values
        is JsonArray -> value
        is JsonPrimitive -> emptyList()
    }
}
