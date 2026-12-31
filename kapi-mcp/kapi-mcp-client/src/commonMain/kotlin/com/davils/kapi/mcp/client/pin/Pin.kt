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

package com.davils.kapi.mcp.client.pin

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject

/**
 * What a server said about something it offers when somebody approved it. Immutable.
 *
 * @property kind what it is.
 * @property name its name, in the words of the server.
 * @property fingerprint the SHA-256 of [definition], whatever the order of its members, as `sha256-` and Base64.
 * @property definition what the server said, as it wrote it.
 * @since 2.3.0
 */
public class Pin(
    public val kind: DefinitionKind,
    public val name: String,
    public val fingerprint: String,
    public val definition: JsonObject,
) {
    private val fields: List<Any?> get() = listOf(kind, name, fingerprint, definition)

    override fun equals(other: Any?): Boolean = other is Pin && fields == other.fields

    override fun hashCode(): Int = fields.hashCode()

    @OptIn(DavilsInternal::class)
    override fun toString(): String = "Pin($kind, ${SafeText.quoted(name)}, ${SafeText.text(fingerprint)})"
}
