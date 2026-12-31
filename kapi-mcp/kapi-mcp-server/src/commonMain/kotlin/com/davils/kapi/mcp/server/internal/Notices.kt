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
import com.davils.kapi.mcp.core.catalog.CatalogSnapshot
import com.davils.kapi.mcp.core.catalog.Offer
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.task.TaskJson
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transform
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration

internal class Notices(
    private val catalog: Catalog,
    private val tasks: Tasks?,
    private val interval: Duration,
) {
    fun ofList(method: String, caller: Caller): Flow<Message.Notification> {
        val offersIn = offersOf.getValue(method)
        val known = offersIn(catalog.snapshotFor(caller))
        val seen = catalog.snapshots.map { _ -> offersIn(catalog.snapshotFor(caller)) }
        val views = seen.onStart { emit(known) }.distinctUntilChanged()
        return paced(views.drop(1)) { Message.Notification(method, EMPTY) }
    }

    fun ofResource(uri: String, caller: Caller): Flow<Message.Notification>? {
        val params = JsonObject(mapOf("uri" to JsonPrimitive(uri)))
        val updates = catalog.updatesOf(uri, caller) ?: return null
        return paced(updates) { Message.Notification(MethodNames.RESOURCE_UPDATED, params) }
    }

    fun ofTask(id: String, inquiry: Inquiry): Flow<Message.Notification>? {
        val notes = tasks?.notesOf(id, inquiry) ?: return null
        return paced(notes) { note -> Message.Notification(MethodNames.TASK_CHANGED, TaskJson.write(note)) }
    }

    private fun <T> paced(changes: Flow<T>, noticeOf: (T) -> Message.Notification): Flow<Message.Notification> =
        changes.transform { change ->
            emit(noticeOf(change))
            delay(interval)
        }

    companion object {
        private val EMPTY: JsonObject = JsonObject(emptyMap())

        private val offersOf: Map<String, (CatalogSnapshot) -> List<Offer<*>>> = mapOf(
            MethodNames.TOOLS_CHANGED to CatalogSnapshot::tools,
            MethodNames.PROMPTS_CHANGED to CatalogSnapshot::prompts,
            MethodNames.RESOURCES_CHANGED to { snapshot -> snapshot.resources + snapshot.templates },
        )

        val lists: Set<String> = offersOf.keys
    }
}
