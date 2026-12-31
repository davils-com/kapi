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
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.longOrNull

/**
 * Keeps numbers as they are written. Whoever turns JSON into other JSON with kotlinx.serialization, as the official
 * SDK does, reads a number as a floating-point one, so `1.50` becomes `1.5` and a long one loses digits.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object ExactNumbers {
    private val NUMBER: Regex = Regex("""-?(0|[1-9]\d*)(\.\d+)?([eE][+-]?\d+)?""")

    /**
     * Marks the numbers of an object that would change.
     *
     * @param json the object.
     * @return an object that equals [json] and stays the same when it is turned into other JSON.
     * @since 2.3.0
     */
    public fun of(json: JsonObject): JsonObject = JsonObject(json.mapValues { [_, value] -> exact(value) })

    private fun exact(value: JsonElement): JsonElement = when (value) {
        is JsonObject -> of(value)
        is JsonArray -> JsonArray(value.map(::exact))
        JsonNull -> value
        is JsonPrimitive -> literal(value)
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun literal(value: JsonPrimitive): JsonPrimitive {
        val isWhole = value.longOrNull?.toString() == value.content
        val isChanging = !value.isString && !isWhole && NUMBER.matches(value.content)
        return value.takeUnless { isChanging } ?: JsonUnquotedLiteral(value.content)
    }
}
