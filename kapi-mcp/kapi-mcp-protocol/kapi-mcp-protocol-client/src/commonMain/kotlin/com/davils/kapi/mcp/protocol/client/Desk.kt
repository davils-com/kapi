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

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject

/**
 * Takes what a server asks for and reports by itself.
 *
 * @since 2.3.0
 */
@DavilsInternal
public interface Desk {
    /**
     * Answers a request of the server. Only a server with a handshake sends one.
     *
     * @param request the request, which may come from an attacker.
     * @return the result, or why there is none.
     * @since 2.3.0
     */
    public suspend fun answer(request: Message.Request): Outcome<JsonObject, ProtocolFailure>

    /**
     * Takes a report of the server, such as that its tools changed.
     *
     * @param notification the report.
     * @since 2.3.0
     */
    public suspend fun heed(notification: Message.Notification)
}
