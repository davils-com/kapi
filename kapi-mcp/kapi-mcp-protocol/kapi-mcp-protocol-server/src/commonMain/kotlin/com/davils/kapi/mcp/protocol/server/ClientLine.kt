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
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration

/**
 * The client of a request, and the way back to it while the request runs.
 *
 * @since 2.3.0
 */
@DavilsInternal
public interface ClientLine {
    /**
     * How the client introduced itself, or `null`.
     *
     * @since 2.3.0
     */
    public val client: Party?

    /**
     * What the client can do.
     *
     * @since 2.3.0
     */
    public val capabilities: JsonObject

    /**
     * The version of the protocol the request speaks.
     *
     * @since 2.3.0
     */
    public val version: String

    /**
     * Tells the client something about the request.
     *
     * @param method what happened.
     * @param params the parameters.
     * @since 2.3.0
     */
    public suspend fun notify(method: String, params: JsonObject)

    /**
     * Asks the client and waits, only in a version with a handshake.
     *
     * @param question the question, as the protocol writes it.
     * @param timeout how long to wait.
     * @return the answer, or why there is none.
     * @since 2.3.0
     */
    public suspend fun ask(question: InputQuestion, timeout: Duration): Outcome<JsonObject, ProtocolFailure>
}
