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
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.ParamsReader
import com.davils.kapi.mcp.server.SubscriptionSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.map
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.CoroutineContext

internal class SessionWatch(
    private val notices: Notices,
    private val settings: SubscriptionSettings,
    context: CoroutineContext,
    private val send: suspend (Message.Notification) -> Unit,
) {
    private val scope: CoroutineScope = CoroutineScope(context + SupervisorJob())

    private val lock: Mutex = Mutex()

    private val resources: MutableMap<String, Job> = mutableMapOf()

    private var isBegun: Boolean = false

    val handlers: Map<String, Handler> = mapOf(
        MethodNames.SUBSCRIBE to Handler(::subscribe),
        MethodNames.UNSUBSCRIBE to Handler(::unsubscribe),
    )

    suspend fun begin(caller: Caller) {
        lock.withLock {
            if (!isBegun) Notices.lists.forEach { method -> val _ = watched(notices.ofList(method, caller)) }
            isBegun = true
        }
    }

    private suspend fun subscribe(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        ParamsReader.uri(inquiry.params).flatMap { uri -> subscribed(uri, inquiry.caller) }

    private suspend fun unsubscribe(inquiry: Inquiry): Outcome<JsonObject, ProtocolFailure> =
        ParamsReader.uri(inquiry.params).map { uri ->
            lock.withLock { resources.remove(uri) }?.cancel()
            EMPTY
        }

    fun close() {
        scope.cancel()
    }

    private suspend fun subscribed(uri: String, caller: Caller): Outcome<JsonObject, ProtocolFailure> {
        val updates = notices.ofResource(uri, caller) ?: return Outcome.Failure(SILENT)
        val isWatched = lock.withLock {
            val hasRoom = uri in resources || resources.size < settings.maxResources
            if (hasRoom && uri !in resources) resources[uri] = watched(updates)
            hasRoom
        }
        return Outcome.Success(EMPTY).takeIf { isWatched } ?: Outcome.Failure(FULL)
    }

    private fun watched(flow: Flow<Message.Notification>): Job =
        scope.launch(start = CoroutineStart.UNDISPATCHED) { val _ = attempted { flow.collect(send) } }

    private companion object {
        val EMPTY: JsonObject = JsonObject(emptyMap())

        val SILENT: ProtocolFailure =
            ProtocolFailure.invalidParams("There is no such resource, or it does not tell of its changes")

        val FULL: ProtocolFailure = ProtocolFailure(ErrorCodes.INTERNAL, "The session is subscribed to too much")
    }
}
