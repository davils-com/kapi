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

import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.core.content.IconTheme
import com.davils.kore.core.failure.isolated
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

private const val SOURCE: String = "src"

private const val SIZES: String = "sizes"

private const val THEME: String = "theme"

internal object IconJson {
    fun write(icon: Icon): JsonObject = buildJsonObject {
        text(name = SOURCE, value = icon.uri)
        text(name = Members.MEDIA_TYPE, value = icon.mediaType)
        filled(SIZES, icon.sizes.map(::JsonPrimitive))
        text(name = THEME, value = icon.theme?.let(::nameOf))
    }

    fun read(members: JsonObject): List<Icon> {
        val entries = (members[Members.ICONS] as? JsonArray).orEmpty()
        return entries.mapNotNull { entry -> (entry as? JsonObject)?.let(::iconOrNull) }
    }

    private fun iconOrNull(members: JsonObject): Icon? {
        val sizes = (members[SIZES] as? JsonArray).orEmpty()
        val theme = Reading.textOrNull(members, THEME)
        val icon = isolated {
            Icon(
                uri = Reading.textIn(members, SOURCE),
                mediaType = Reading.textOrNull(members, Members.MEDIA_TYPE),
                sizes = sizes.mapNotNull { size -> size.textOrNull() },
                theme = IconTheme.entries.firstOrNull { entry -> nameOf(entry) == theme },
            )
        }
        return icon.getOrNull()
    }

    private fun nameOf(theme: IconTheme): String = when (theme) {
        IconTheme.Light -> "light"
        IconTheme.Dark -> "dark"
    }
}
