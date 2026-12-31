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
import com.davils.kapi.mcp.protocol.core.internal.Reading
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
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

private const val ID: String = "taskId"

private const val STATUS: String = "status"

private const val CREATED: String = "createdAt"

private const val UPDATED: String = "lastUpdatedAt"

private const val TIME_TO_LIVE: String = "ttlMs"

private const val POLL_INTERVAL: String = "pollIntervalMs"

/**
 * Writes and reads tasks.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object TaskJson {
    private val members: Set<String> =
        setOf(ID, STATUS, CREATED, UPDATED, TIME_TO_LIVE, POLL_INTERVAL, ResultTypes.MEMBER)

    /**
     * Writes a task as it is in an answer and in a notification.
     *
     * @param note the task.
     * @return its members.
     * @since 2.3.0
     */
    public fun write(note: TaskNote): JsonObject = buildJsonObject {
        text(name = ID, value = note.id)
        text(name = STATUS, value = note.status.text)
        text(name = CREATED, value = note.createdAt.toString())
        text(name = UPDATED, value = note.updatedAt.toString())
        put(TIME_TO_LIVE, note.timeToLive?.let { time -> JsonPrimitive(time.inWholeMilliseconds) } ?: JsonNull)
        note.pollInterval?.let { time -> put(POLL_INTERVAL, JsonPrimitive(time.inWholeMilliseconds)) }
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
     * Reads a task. What it says about the time counts for nothing if it cannot be read.
     *
     * @param json the task as it is in an answer or in a notification, which may come from an attacker.
     * @return the task, or why it is none.
     * @since 2.3.0
     */
    public fun read(json: JsonObject): Outcome<TaskNote, String> = Reading.of {
        val text = Reading.textIn(json, STATUS)
        val status = TaskStatus.entries.firstOrNull { status -> status.text == text }
        TaskNote(
            id = Reading.textIn(json, ID),
            status = requireNotNull(status) { "$STATUS must be one of the protocol" },
            createdAt = momentIn(json, CREATED),
            updatedAt = momentIn(json, UPDATED),
            timeToLive = Reading.countIn(json, TIME_TO_LIVE)?.milliseconds,
            pollInterval = Reading.countIn(json, POLL_INTERVAL)?.milliseconds,
            detail = JsonObject(json - members),
        )
    }

    /**
     * Returns how a task ended.
     *
     * @param note the task.
     * @return its result or its failure, or `null` if it has neither.
     * @since 2.3.0
     */
    public fun outcomeOf(note: TaskNote): Outcome<JsonObject, ProtocolFailure>? {
        val result = note.detail[Rpc.RESULT] as? JsonObject
        val failure = note.detail[Rpc.ERROR]?.let(FailureJson::read)
        return result?.let { found -> Outcome.Success(found) } ?: failure?.let { found -> Outcome.Failure(found) }
    }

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

    private fun momentIn(json: JsonObject, name: String): Instant =
        Reading.textOrNull(json, name)?.let(Instant::parseOrNull) ?: Instant.fromEpochMilliseconds(0)
}
