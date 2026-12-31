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

import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.json.ResultTypes
import com.davils.kapi.mcp.protocol.core.json.SubscriptionJson
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.SubscriptionFilter
import com.davils.kapi.mcp.server.SubscriptionSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.CoroutineContext

internal class Subscriptions(catalog: Catalog, private val settings: SubscriptionSettings) {
    private val notices: Notices = Notices(catalog, settings.interval)

    private val places: Places =
        Places(total = settings.maxListeners, perPrincipal = settings.maxListenersPerPrincipal)

    private val over: MutableStateFlow<Boolean> = MutableStateFlow(false)

    suspend fun listen(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        SubscriptionJson.read(inquiry.params).flatMap { wanted -> placed(inquiry, wanted) }

    fun watch(context: CoroutineContext, send: suspend (Message.Notification) -> Unit): SessionWatch =
        SessionWatch(notices = notices, settings = settings, context = context, send = send)

    fun end() {
        over.value = true
    }

    private suspend fun placed(inquiry: Inquiry, wanted: SubscriptionFilter): Outcome<JsonObject, ProtocolFailure> {
        val principal = inquiry.caller.principal
        if (!places.take(principal)) return Outcome.Failure(FULL)
        try {
            listening(wanted, inquiry)
        } finally {
            places.leave(principal)
        }
        return Outcome.Success(SubscriptionJson.stamped(COMPLETE, inquiry.id))
    }

    private suspend fun listening(wanted: SubscriptionFilter, inquiry: Inquiry) {
        val telling = wanted.resources.asSequence().mapNotNull { uri -> updatesOf(uri, inquiry.caller) }
        val updates = telling.take(settings.maxResources).toMap()
        val lists = wanted.lists.map { method -> notices.ofList(method, inquiry.caller) }
        val agreed = SubscriptionFilter(lists = wanted.lists, resources = updates.keys.toList())
        coroutineScope {
            val heard = Channel<Message.Notification>()
            (lists + updates.values).forEach { changes ->
                launch(start = CoroutineStart.UNDISPATCHED) { changes.collect(heard::send) }
            }
            inquiry.notify(MethodNames.ACKNOWLEDGED, stamped(SubscriptionJson.write(agreed), inquiry))
            launch {
                for (notice in heard) inquiry.notify(notice.method, stamped(notice.params, inquiry))
            }
            over.takeWhile { isOver -> !isOver }.collect()
            coroutineContext.cancelChildren()
        }
    }

    private fun updatesOf(uri: String, caller: Caller): Pair<String, Flow<Message.Notification>>? =
        notices.ofResource(uri, caller)?.let { updates -> uri to updates }

    private fun stamped(params: JsonObject, inquiry: Inquiry): JsonObject = SubscriptionJson.stamped(params, inquiry.id)

    private companion object {
        val COMPLETE: JsonObject = JsonObject(mapOf(ResultTypes.MEMBER to JsonPrimitive(ResultTypes.COMPLETE)))

        val FULL: ProtocolFailure = ProtocolFailure(ErrorCodes.INTERNAL, "Too many clients listen already")
    }
}
