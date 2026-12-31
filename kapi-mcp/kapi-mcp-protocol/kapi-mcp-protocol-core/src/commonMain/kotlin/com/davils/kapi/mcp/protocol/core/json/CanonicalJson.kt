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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Writes JSON the same way whatever the order of its members, to compare or to sign it.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object CanonicalJson {
    /**
     * Writes a value with the members of every object in the order of their names.
     *
     * @param value the value.
     * @return the text.
     * @since 2.3.0
     */
    public fun write(value: JsonElement): String = ordered(value).toString()

    private fun ordered(value: JsonElement): JsonElement = when (value) {
        is JsonObject -> JsonObject(value.keys.sorted().associateWith { name -> ordered(value.getValue(name)) })
        is JsonArray -> JsonArray(value.map(::ordered))
        is JsonPrimitive -> value
    }
}
