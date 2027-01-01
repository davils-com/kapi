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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kapi.mcp.client.internal.listening.Receipts
import com.davils.kapi.mcp.client.listening.ServerChange
import com.davils.kapi.mcp.protocol.client.Desk
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject

@OptIn(DavilsInternal::class)
internal class Reception(
    private val answerer: Answerer,
    receipts: Receipts,
    remote: () -> Remote,
    log: (JsonObject) -> Unit,
    report: (ServerChange) -> Unit,
) : Desk {
    private val notices: Map<String, (JsonObject) -> Unit> = mapOf(
        MethodNames.TOOLS_CHANGED to { _ ->
            remote().tools.expire()
            report(ServerChange.Definitions(DefinitionKind.Tool))
        },
        MethodNames.PROMPTS_CHANGED to { _ ->
            remote().prompts.expire()
            report(ServerChange.Definitions(DefinitionKind.Prompt))
        },
        MethodNames.RESOURCES_CHANGED to { _ ->
            remote().expireResources()
            report(ServerChange.Definitions(DefinitionKind.Resource))
            report(ServerChange.Definitions(DefinitionKind.Template))
        },
        MethodNames.RESOURCE_UPDATED to { params ->
            Replies.textIn(params, "uri")?.let { uri ->
                remote().expireResource(uri)
                report(ServerChange.Contents(uri))
            }
        },
        MethodNames.ACKNOWLEDGED to receipts::arrived,
        MethodNames.LOGGED to log,
    )

    override suspend fun answer(request: Message.Request): Outcome<JsonObject, ProtocolFailure> =
        answerer.answer(request.id.content, InputQuestion(request.method, request.params), Origin.UNKNOWN)

    override suspend fun heed(notification: Message.Notification) {
        notices[notification.method]?.invoke(notification.params)
    }
}
