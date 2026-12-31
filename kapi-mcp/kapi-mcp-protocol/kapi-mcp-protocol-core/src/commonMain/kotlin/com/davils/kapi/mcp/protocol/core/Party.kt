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

package com.davils.kapi.mcp.protocol.core

import com.davils.kapi.mcp.core.content.Icon
import com.davils.kapi.mcp.protocol.core.internal.IconJson
import com.davils.kapi.mcp.protocol.core.internal.Members
import com.davils.kapi.mcp.protocol.core.internal.filled
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kapi.mcp.protocol.core.internal.textOrNull
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

private const val MAX_LENGTH: Int = 256

/**
 * How one side of a conversation introduces itself. Immutable.
 *
 * @property name the name, which the other side can choose freely.
 * @property version the version.
 * @property title the name for people, or `null`.
 * @param icons the icons the other side may show.
 * @since 2.3.0
 */
@DavilsInternal
public class Party(
    public val name: String,
    public val version: String,
    public val title: String? = null,
    icons: List<Icon> = emptyList(),
) {
    /**
     * The icons the other side may show.
     *
     * @since 2.3.0
     */
    public val icons: List<Icon> = icons.immutableList()

    private val fields: List<Any?> get() = listOf(name, version, title, icons)

    /**
     * Returns the introduction as JSON.
     *
     * @return the object the protocol calls an implementation.
     * @since 2.3.0
     */
    public fun toJson(): JsonObject = buildJsonObject {
        text(name = Members.NAME, value = name)
        text(name = Members.TITLE, value = title)
        text(name = Members.VERSION, value = version)
        filled(Members.ICONS, icons.map(IconJson::write))
    }

    override fun equals(other: Any?): Boolean = other is Party && fields == other.fields

    override fun hashCode(): Int = fields.hashCode()

    override fun toString(): String = "Party(${SafeText.quoted(name)}, ${SafeText.quoted(version)})"

    /**
     * Reads introductions.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * Reads how the other side introduces itself, without its icons.
         *
         * @param value the introduction, which may come from an attacker.
         * @return the introduction, or `null` if [value] lacks a name or a version, or one is longer than 256
         * characters.
         * @since 2.3.0
         */
        public fun ofOrNull(value: JsonElement): Party? {
            val members = (value as? JsonObject).orEmpty()
            val name = textIn(members, Members.NAME)
            val version = textIn(members, Members.VERSION)
            if (name == null || version == null) return null
            return Party(name = name, version = version, title = textIn(members, Members.TITLE))
        }

        private fun textIn(members: Map<String, JsonElement>, name: String): String? =
            members[name]?.textOrNull()?.takeIf { text -> text.length <= MAX_LENGTH }
    }
}
