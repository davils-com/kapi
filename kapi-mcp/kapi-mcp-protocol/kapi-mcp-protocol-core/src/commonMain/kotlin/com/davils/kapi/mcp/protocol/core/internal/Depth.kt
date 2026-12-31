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

package com.davils.kapi.mcp.protocol.core.internal

import com.davils.kapi.mcp.core.ContributionLimits
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

internal object Depth {
    private const val MOST: Long = ContributionLimits.MAX_CALL_DEPTH + 1L

    fun of(value: JsonElement?): Int {
        val number = (value as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)?.longOrNull ?: 0L
        return number.coerceIn(minimumValue = 0L, maximumValue = MOST).toInt()
    }
}
