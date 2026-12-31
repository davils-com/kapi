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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

internal object IconJson {
    fun write(icon: Icon): JsonObject = buildJsonObject {
        text(name = "src", value = icon.uri)
        text(name = Members.MEDIA_TYPE, value = icon.mediaType)
        filled("sizes", icon.sizes.map(::JsonPrimitive))
        text(name = "theme", value = icon.theme?.let(::nameOf))
    }

    private fun nameOf(theme: IconTheme): String = when (theme) {
        IconTheme.Light -> "light"
        IconTheme.Dark -> "dark"
    }
}
