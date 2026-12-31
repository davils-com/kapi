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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.RequestMeta
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.server.ClientLine
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

internal class Methods(catalog: Catalog, profile: ServerProfile) {
    private val freshness: Freshness = Freshness(profile)

    private val lists: Lists = Lists(catalog, profile, freshness)

    private val calls: Calls = Calls(catalog, freshness, AnyRounds(profile.questions))

    private val handlers: Map<String, suspend (Inquiry) -> Outcome<JsonObject, ProtocolFailure>> = mapOf(
        MethodNames.LIST_TOOLS to { inquiry -> lists.tools(inquiry) },
        MethodNames.CALL_TOOL to calls::tool,
        MethodNames.LIST_RESOURCES to { inquiry -> lists.resources(inquiry) },
        MethodNames.LIST_TEMPLATES to { inquiry -> lists.templates(inquiry) },
        MethodNames.READ_RESOURCE to calls::resource,
        MethodNames.LIST_PROMPTS to { inquiry -> lists.prompts(inquiry) },
        MethodNames.GET_PROMPT to calls::prompt,
        MethodNames.COMPLETE to calls::completion,
    )

    fun isKnown(method: String): Boolean = method in handlers || method == MethodNames.DISCOVER

    suspend fun serve(
        request: Message.Request,
        client: ClientLine,
        flight: Flight,
    ): Outcome<JsonObject, ProtocolFailure> {
        val handler = handlers[request.method] ?: return Outcome.Failure(UNKNOWN)
        return RequestMeta.of(request.params).flatMap { meta ->
            withContext(flight.origin) {
                handler(Inquiry(request = request, meta = meta, principal = flight.principal, client = client))
            }
        }
    }

    companion object {
        val UNKNOWN: ProtocolFailure = ProtocolFailure(ErrorCodes.METHOD_NOT_FOUND, "There is no such method")
    }
}
