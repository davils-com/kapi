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

import com.davils.kapi.mcp.core.content.Annotations
import com.davils.kapi.mcp.core.content.Audience
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

internal object AnnotationsJson {
    fun write(annotations: Annotations): JsonObject = buildJsonObject {
        val names = annotations.audience.sorted().map(::nameOf)
        filled(name = "audience", values = names.map(::JsonPrimitive))
        annotations.priority?.let { priority -> put("priority", JsonPrimitive(priority)) }
        text(name = "lastModified", value = annotations.lastModified?.toString())
    }

    fun nameOf(audience: Audience): String = when (audience) {
        Audience.User -> "user"
        Audience.Assistant -> "assistant"
    }
}
