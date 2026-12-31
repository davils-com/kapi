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
import com.davils.kore.core.annotation.DavilsInternal

/**
 * Takes the messages of a [Conversation] to its server.
 *
 * @param F why a message does not arrive.
 * @since 2.3.0
 */
@DavilsInternal
public interface Outlet<F : Any> {
    /**
     * Sends a message. A connection that has one exchange per request keeps a request until its answer was
     * [received][Conversation.receive], so cancelling the call ends the exchange.
     *
     * @param message the message.
     * @return why the message or its answer did not arrive, or `null` if it did.
     * @since 2.3.0
     */
    public suspend fun send(message: Message): F?

    /**
     * Whether a server that fails this way may be one of an older version, which needs a handshake first. It is only
     * asked about a failure to arrive and about a server that says nothing.
     *
     * @param failure why the first question has no answer, or `null` if the server said nothing in time.
     * @return whether a handshake is worth a try.
     * @since 2.3.0
     */
    public fun isHandshakeLikely(failure: F?): Boolean
}
