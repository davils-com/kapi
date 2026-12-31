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

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive

internal fun JsonElement.textOrNull(): String? = (this as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content

internal fun JsonObjectBuilder.text(name: String, value: String?) {
    val text = value ?: return
    put(name, JsonPrimitive(text))
}

internal fun JsonObjectBuilder.flag(name: String, value: Boolean) {
    put(name, JsonPrimitive(value))
}

internal fun JsonObjectBuilder.filled(name: String, value: JsonObject) {
    if (value.isNotEmpty()) put(name, value)
}

internal fun JsonObjectBuilder.filled(name: String, values: List<JsonElement>) {
    if (values.isNotEmpty()) put(name, JsonArray(values))
}
