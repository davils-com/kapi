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

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject

/**
 * Serves the requests of a conversation, except the handshake and `ping`.
 *
 * @since 2.3.0
 */
@DavilsInternal
public fun interface Service {
    /**
     * Serves a request. Runs beside the other requests of the conversation and is cancelled when the client gives the
     * request up or the conversation ends.
     *
     * @param request the request.
     * @param client who asks, and the way back to it.
     * @return the result, or why there is none; a failure that is thrown is hidden from the client.
     * @since 2.3.0
     */
    public suspend fun serve(request: Message.Request, client: ClientLine): Outcome<JsonObject, ProtocolFailure>
}
