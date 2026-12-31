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

package com.davils.kapi.mcp.client

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject

private const val NAMELESS: String = "nameless"

/**
 * How a server introduces itself. Everything but [protocolVersion] is the free choice of the server, so neither the
 * name nor the instructions prove anything. Immutable.
 *
 * @property protocolVersion the version of the protocol both sides speak.
 * @property name the name of the server, for programs, or `null` if it says nothing useful.
 * @property title the name of the server for people, or `null`.
 * @property version the version of the server, or `null`.
 * @property instructions what a model should know to use the server, or `null`; also `null` as long as nobody approved
 * them.
 * @property capabilities what the server can do, as the protocol writes it.
 * @since 2.3.0
 */
public class ServerDetails internal constructor(
    public val protocolVersion: String,
    public val name: String?,
    public val title: String?,
    public val version: String?,
    public val instructions: String?,
    public val capabilities: JsonObject,
) {
    /**
     * Whether the server has something of a kind.
     *
     * @param kind the kind.
     * @return whether it says so.
     * @since 2.3.0
     */
    public fun offers(kind: DefinitionKind): Boolean = when (kind) {
        DefinitionKind.Tool -> "tools" in capabilities
        DefinitionKind.Resource, DefinitionKind.Template -> "resources" in capabilities
        DefinitionKind.Prompt -> "prompts" in capabilities
        DefinitionKind.Instructions -> instructions != null
    }

    @OptIn(DavilsInternal::class)
    override fun toString(): String =
        "ServerDetails(${SafeText.text(protocolVersion)}, ${name?.let(SafeText::quoted) ?: NAMELESS})"
}
