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
import com.davils.kapi.mcp.server.SubscriptionSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

internal class Methods(catalog: Catalog, private val profile: ServerProfile, scope: CoroutineScope) {
    private val sealed: SealedRounds = SealedRounds(profile.questions)

    private val tasks: Tasks? = Tasks(profile.tasks, sealed, scope).takeIf { profile.tasks.isEnabled }

    val subscriptions: Subscriptions? = profile.subscriptions
        .takeIf(SubscriptionSettings::isEnabled)
        ?.let { settings -> Subscriptions(settings, Notices(catalog, tasks, settings.interval)) }

    private val freshness: Freshness = Freshness(profile)

    private val lists: Lists = Lists(catalog, profile, freshness)

    private val calls: Calls = Calls(
        catalog = catalog,
        freshness = freshness,
        rounds = AnyRounds(sealed = sealed, open = OpenRounds(profile.questions)),
        tasks = tasks,
    )

    private val shared: Map<String, Handler> = mapOf(
        MethodNames.LIST_TOOLS to Handler { inquiry -> lists.tools(inquiry) },
        MethodNames.CALL_TOOL to Handler(calls::tool),
        MethodNames.LIST_RESOURCES to Handler { inquiry -> lists.resources(inquiry) },
        MethodNames.LIST_TEMPLATES to Handler { inquiry -> lists.templates(inquiry) },
        MethodNames.READ_RESOURCE to Handler(calls::resource),
        MethodNames.LIST_PROMPTS to Handler { inquiry -> lists.prompts(inquiry) },
        MethodNames.GET_PROMPT to Handler(calls::prompt),
        MethodNames.COMPLETE to Handler(calls::completion),
    )

    private val stateless: Map<String, Handler> =
        shared + subscriptions?.handlers.orEmpty() + tasks?.handlers.orEmpty()

    fun volume(): Volume? = Volume(profile.logging.level).takeIf { profile.logging.isEnabled }

    fun isKnown(method: String): Boolean = method in stateless || method == MethodNames.DISCOVER

    suspend fun serve(
        request: Message.Request,
        client: ClientLine,
        flight: Flight,
    ): Outcome<JsonObject, ProtocolFailure> = RequestMeta.of(request.params).flatMap { meta ->
        val inquiry = Inquiry(
            request = request,
            meta = meta,
            flight = flight,
            client = client,
            logging = profile.logging,
        )
        inquiry.watch?.begin(inquiry.caller)
        handlerOf(inquiry)?.let { handler -> withContext(flight.origin) { handler.handle(inquiry) } }
            ?: Outcome.Failure(UNKNOWN)
    }

    private fun handlerOf(inquiry: Inquiry): Handler? {
        val handlers = stateless.takeIf { inquiry.isStateless } ?: (shared + inquiry.sessionHandlers)
        return handlers[inquiry.method]
    }

    companion object {
        val UNKNOWN: ProtocolFailure = ProtocolFailure(ErrorCodes.METHOD_NOT_FOUND, "There is no such method")
    }
}
