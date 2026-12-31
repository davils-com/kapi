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
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonPrimitive

/**
 * Takes what a conversation sends.
 *
 * @since 2.3.0
 */
@DavilsInternal
public fun interface Outlet {
    /**
     * Sends a message.
     *
     * @param message the message.
     * @param relatedTo the id of the request it belongs to, or `null` if it belongs to none.
     * @since 2.3.0
     */
    public suspend fun send(message: Message, relatedTo: JsonPrimitive?)
}
