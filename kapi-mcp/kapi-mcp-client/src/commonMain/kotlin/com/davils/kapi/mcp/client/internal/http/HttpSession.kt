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

package com.davils.kapi.mcp.client.internal.http

import com.davils.kapi.mcp.client.internal.Replies
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.core.header.HeaderNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.runtime.core.response.Headers
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome

@OptIn(DavilsInternal::class)
internal data class HttpSession(val version: String, val id: String?) {
    companion object {
        fun of(answer: Message.Answer, headers: Headers): HttpSession? {
            val result = (answer.outcome as? Outcome.Success)?.value ?: return null
            val version = Replies.textIn(result, "protocolVersion") ?: ProtocolVersions.HANDSHAKE
            return HttpSession(version = version, id = headers[HeaderNames.SESSION])
        }
    }
}
