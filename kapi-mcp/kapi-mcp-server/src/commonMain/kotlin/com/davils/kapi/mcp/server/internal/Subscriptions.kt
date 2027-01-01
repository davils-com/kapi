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

import com.davils.kapi.mcp.core.call.Places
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration

internal class Subscriptions(private val settings: SubscriptionSettings, private val notices: Notices) {
    private val places: Places =
        Places(total = settings.maxListeners, perPrincipal = settings.maxListenersPerPrincipal)

    private val over: MutableStateFlow<Boolean> = MutableStateFlow(false)

    val handlers: Map<String, Handler> = mapOf(MethodNames.LISTEN to Handler(::listen))

    fun watch(context: CoroutineContext, send: suspend (Message.Notification) -> Unit): SessionWatch =
        SessionWatch(notices = notices, settings = settings, context = context, send = send)

    fun end() {
        over.value = true
    }

    private suspend fun listen(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        SubscriptionJson.read(inquiry.params).flatMap { wanted ->
            val lacking = Abilities.tasksLackingIn(inquiry.capabilities)?.takeIf { wanted.tasks.isNotEmpty() }
            lacking?.let { found -> Outcome.Failure(Abilities.refusalFor(found)) } ?: placed(inquiry, wanted)
        }

    private suspend fun placed(inquiry: Inquiry, wanted: SubscriptionFilter): Outcome<JsonObject, ProtocolFailure> {
        val principal = inquiry.caller.principal
        if (!places.take(principal)) return Outcome.Failure(FULL)
        try {
            val longest = Duration.INFINITE.takeIf { principal == null } ?: settings.maxListening
            val _ = withTimeoutOrNull(longest) { listening(wanted, inquiry) }
        } finally {
            places.leave(principal)
        }
        return Outcome.Success(SubscriptionJson.stamped(COMPLETE, inquiry.id))
    }

    private suspend fun listening(wanted: SubscriptionFilter, inquiry: Inquiry) {
        val lists = wanted.lists.map { method -> notices.ofList(method, inquiry.caller) }
        val resources = telling(wanted.resources) { uri -> notices.ofResource(uri, inquiry.caller) }
        val tasks = telling(wanted.tasks) { id -> notices.ofTask(id, inquiry) }
        val agreed = SubscriptionFilter(
            lists = wanted.lists,
            resources = resources.keys.toList(),
            tasks = tasks.keys.toList(),
        )
        coroutineScope {
            val heard = Channel<Message.Notification>()
            (lists + resources.values + tasks.values).forEach { changes ->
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

    private fun telling(
        names: List<String>,
        changesOf: (String) -> Flow<Message.Notification>?,
    ): Map<String, Flow<Message.Notification>> {
        val found = names.asSequence().mapNotNull { name -> changesOf(name)?.let { changes -> name to changes } }
        return found.take(settings.maxResources).toMap()
    }

    private fun stamped(params: JsonObject, inquiry: Inquiry): JsonObject = SubscriptionJson.stamped(params, inquiry.id)

    private companion object {
        val COMPLETE: JsonObject = JsonObject(mapOf(ResultTypes.MEMBER to JsonPrimitive(ResultTypes.COMPLETE)))

        val FULL: ProtocolFailure = ProtocolFailure(ErrorCodes.INTERNAL, "Too many clients listen already")
    }
}
