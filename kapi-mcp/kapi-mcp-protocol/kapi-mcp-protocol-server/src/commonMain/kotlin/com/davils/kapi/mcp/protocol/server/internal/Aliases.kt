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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.protocol.server.internal

import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kore.core.annotation.DavilsInternal

internal object Aliases {
    private const val PREFIX: String = "com.davils.kapi/"

    private val hidden: Set<String> = setOf(MethodNames.GET_TASK, MethodNames.CANCEL_TASK)

    fun hiding(message: Message): Message {
        val request = (message as? Message.Request)?.takeIf { asked -> asked.method in hidden } ?: return message
        return Message.Request(id = request.id, method = PREFIX + request.method, params = request.params)
    }

    fun nameOf(method: String): String = method.removePrefix(PREFIX).takeIf(hidden::contains) ?: method
}
