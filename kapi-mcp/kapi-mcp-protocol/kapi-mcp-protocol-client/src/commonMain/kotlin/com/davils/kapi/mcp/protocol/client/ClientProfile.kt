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
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * What a client is and how it opens a conversation. Immutable.
 *
 * @property client how the client introduces itself.
 * @property capabilities what the client can do for a server, as the protocol writes it.
 * @property mode which versions the client speaks.
 * @property probeTimeout how long a server may take for the question whether it needs a handshake, at most
 * [MAX_OPENING].
 * @property openTimeout how long a server may take for the handshake, at most [MAX_OPENING].
 * @property handshakeCapabilities what the client can do for a server that needs a handshake.
 * @since 2.3.0
 */
@DavilsInternal
public class ClientProfile(
    public val client: Party,
    public val capabilities: JsonObject,
    public val mode: NegotiationMode,
    public val probeTimeout: Duration,
    public val openTimeout: Duration,
    public val handshakeCapabilities: JsonObject = capabilities,
) {
    override fun toString(): String = "ClientProfile($client, $mode)"

    /**
     * What every profile has in common.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * The longest a server may take to open a conversation. The SDK gives up then, whatever a profile says.
         *
         * @since 2.3.0
         */
        public val MAX_OPENING: Duration = 1.minutes
    }
}
