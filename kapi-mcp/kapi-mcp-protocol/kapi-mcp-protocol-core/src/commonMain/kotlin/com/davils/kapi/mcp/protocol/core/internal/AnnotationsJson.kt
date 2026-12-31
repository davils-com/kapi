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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlin.time.Instant

private const val AUDIENCE: String = "audience"

private const val PRIORITY: String = "priority"

private const val LAST_MODIFIED: String = "lastModified"

internal object AnnotationsJson {
    fun write(annotations: Annotations): JsonObject = buildJsonObject {
        val names = annotations.audience.sorted().map(::nameOf)
        filled(name = AUDIENCE, values = names.map(::JsonPrimitive))
        annotations.priority?.let { priority -> put(PRIORITY, JsonPrimitive(priority)) }
        text(name = LAST_MODIFIED, value = annotations.lastModified?.toString())
    }

    fun read(members: JsonObject): Annotations {
        val found = members[Members.ANNOTATIONS] as? JsonObject ?: return Annotations.EMPTY
        val audience = (found[AUDIENCE] as? JsonArray).orEmpty()
        return Annotations(
            audience = audience.mapNotNull { name -> name.textOrNull()?.let(::audienceOrNull) }.toSet(),
            priority = (found[PRIORITY] as? JsonPrimitive)?.doubleOrNull?.takeIf { value -> value in 0.0..1.0 },
            lastModified = Reading.textOrNull(found, LAST_MODIFIED)?.let(Instant::parseOrNull),
        )
    }

    fun audienceOrNull(name: String): Audience? = Audience.entries.firstOrNull { entry -> nameOf(entry) == name }

    fun nameOf(audience: Audience): String = when (audience) {
        Audience.User -> "user"
        Audience.Assistant -> "assistant"
    }
}
