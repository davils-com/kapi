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

package com.davils.kapi.mcp.protocol.server

import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration

/**
 * What a server says about itself before anything else. Immutable.
 *
 * @property server its name and version.
 * @property capabilities what it can do, as the protocol writes it.
 * @property instructions how a model should use it, or `null`.
 * @property timeToLive how long a client may keep what the server says about itself.
 * @property isShared whether every caller gets the same.
 * @property versions the versions of the protocol it speaks, the one it likes best first.
 * @property extensions what it can do beyond the protocol; a client that begins with a handshake does not learn it.
 * @since 2.3.0
 */
@DavilsInternal
public class Introduction(
    public val server: Party,
    public val capabilities: JsonObject,
    public val instructions: String? = null,
    public val timeToLive: Duration = Duration.ZERO,
    public val isShared: Boolean = false,
    public val versions: List<String> = listOf(ProtocolVersions.STATELESS),
    public val extensions: JsonObject = JsonObject(emptyMap()),
) {
    override fun toString(): String = "Introduction($server)"
}
