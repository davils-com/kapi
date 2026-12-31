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

package com.davils.kapi.mcp.protocol.client

import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.JsonObject

/**
 * How a server introduces itself. Everything but the version is the free choice of the server. Immutable.
 *
 * @property version the version of the protocol both sides speak.
 * @property server who the server says it is, or `null` if it says nothing useful.
 * @property capabilities what the server can do, as the protocol writes it.
 * @property instructions how to use the server, for a model, or `null`.
 * @since 2.3.0
 */
@DavilsInternal
public class ServerIntroduction(
    public val version: String,
    public val server: Party?,
    public val capabilities: JsonObject,
    public val instructions: String?,
) {
    override fun toString(): String = "ServerIntroduction(${SafeText.text(version)}, ${server ?: "nameless"})"
}
