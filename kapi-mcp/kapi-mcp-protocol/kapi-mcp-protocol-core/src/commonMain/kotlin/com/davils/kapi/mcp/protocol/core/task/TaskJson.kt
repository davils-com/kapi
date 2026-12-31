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

package com.davils.kapi.mcp.protocol.core.task

import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.protocol.core.internal.FailureJson
import com.davils.kapi.mcp.protocol.core.internal.Rpc
import com.davils.kapi.mcp.protocol.core.internal.text
import com.davils.kapi.mcp.protocol.core.json.InputRoundJson
import com.davils.kapi.mcp.protocol.core.json.ResultTypes
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Writes tasks.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object TaskJson {
    /**
     * Writes a task as it is in an answer and in a notification.
     *
     * @param note the task.
     * @return its members.
     * @since 2.3.0
     */
    public fun write(note: TaskNote): JsonObject = buildJsonObject {
        text(name = "taskId", value = note.id)
        text(name = "status", value = note.status.text)
        text(name = "createdAt", value = note.createdAt.toString())
        text(name = "lastUpdatedAt", value = note.updatedAt.toString())
        put("ttlMs", note.timeToLive?.let { time -> JsonPrimitive(time.inWholeMilliseconds) } ?: JsonNull)
        note.pollInterval?.let { time -> put("pollIntervalMs", JsonPrimitive(time.inWholeMilliseconds)) }
        note.detail.forEach { [name, value] -> put(name, value) }
    }

    /**
     * Writes the answer to a call that goes on as a task.
     *
     * @param note the task.
     * @return the result of the call.
     * @since 2.3.0
     */
    public fun created(note: TaskNote): JsonObject =
        JsonObject(mapOf(ResultTypes.MEMBER to JsonPrimitive(ResultTypes.TASK)) + write(note))

    /**
     * Writes what a task needs to know.
     *
     * @param requests the questions by the keys their answers have.
     * @return the detail of the task.
     * @since 2.3.0
     */
    public fun asking(requests: Map<String, InputRequest>): JsonObject = InputRoundJson.requests(requests)

    /**
     * Writes how a call that is a task ended.
     *
     * @param outcome its result, or what failed.
     * @return the detail of the task.
     * @since 2.3.0
     */
    public fun ended(outcome: Outcome<JsonObject, ProtocolFailure>): JsonObject = when (outcome) {
        is Outcome.Success -> JsonObject(mapOf(Rpc.RESULT to outcome.value))
        is Outcome.Failure -> JsonObject(mapOf(Rpc.ERROR to FailureJson.write(outcome.failure)))
    }
}
