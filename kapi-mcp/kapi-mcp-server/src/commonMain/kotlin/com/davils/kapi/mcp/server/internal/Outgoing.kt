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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.runtime.core.framing.ServerSentEvent
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome

@OptIn(DavilsInternal::class)
internal class Outgoing(
    val text: String,
    val isAnswer: Boolean = false,
    val id: String? = null,
    val status: Int = HttpStatus.OK,
) {
    fun toEvent(): ServerSentEvent = ServerSentEvent(data = text, id = id)

    companion object {
        fun of(message: Message, id: String? = null): Outgoing = Outgoing(
            text = message.toJson().toString(),
            isAnswer = message is Message.Answer,
            id = id,
            status = statusOf(message),
        )

        private fun statusOf(message: Message): Int {
            val outcome = (message as? Message.Answer)?.outcome as? Outcome.Failure ?: return HttpStatus.OK
            val isIncapable = outcome.failure.code == ErrorCodes.MISSING_CAPABILITY
            return HttpStatus.BAD_REQUEST.takeIf { isIncapable } ?: HttpStatus.OK
        }
    }
}
