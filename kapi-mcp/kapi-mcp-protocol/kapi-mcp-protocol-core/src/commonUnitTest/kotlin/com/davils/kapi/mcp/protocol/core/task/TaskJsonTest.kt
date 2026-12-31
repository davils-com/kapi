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

package com.davils.kapi.mcp.protocol.core.task

import com.davils.kapi.mcp.core.reply.InputRequest
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val TIMES: String = """"createdAt":"1970-01-01T00:00:00Z","lastUpdatedAt":"1970-01-01T00:01:00Z""""

private val begun: Instant = Instant.fromEpochSeconds(0)

private fun objectOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

private fun noteOf(status: TaskStatus, detail: JsonObject = JsonObject(emptyMap())): TaskNote =
    TaskNote(id = "a", status = status, createdAt = begun, updatedAt = begun + 1.minutes, detail = detail)

class TaskJsonTest : FunSpec({
    test("a task says how far it is and how long it is kept") {
        TaskJson.write(noteOf(TaskStatus.Working)) shouldBe
            objectOf("""{"taskId":"a","status":"working",$TIMES,"ttlMs":null}""")
        val kept = TaskNote(
            id = "a",
            status = TaskStatus.Cancelled,
            createdAt = begun,
            updatedAt = begun + 1.minutes,
            timeToLive = 1.minutes,
            pollInterval = 1.seconds,
        )
        TaskJson.created(kept) shouldBe objectOf(
            """{"resultType":"task","taskId":"a","status":"cancelled",$TIMES,"ttlMs":60000,"pollIntervalMs":1000}""",
        )
        kept.toString() shouldBe "TaskNote(cancelled)"
    }

    test("a task holds what belongs to its status") {
        val result = TaskJson.ended(Outcome.Success(objectOf("""{"content":[]}""")))
        result shouldBe objectOf("""{"result":{"content":[]}}""")
        TaskJson.write(noteOf(TaskStatus.Completed, result))["result"] shouldBe objectOf("""{"content":[]}""")

        val refused = ProtocolFailure.invalidParams(message = "no", data = objectOf("""{"a":1}"""))
        TaskJson.ended(Outcome.Failure(refused)) shouldBe
            objectOf("""{"error":{"code":-32602,"message":"no","data":{"a":1}}}""")

        val link = InputRequest.Link(key = "b", message = "Visit", url = "https://example.com")
        val asked = TaskJson.asking(mapOf("0:b" to link))
        asked.getValue("inputRequests").jsonObject.keys shouldBe setOf("0:b")
    }

    test("only a task that ended changes no more") {
        val final = TaskStatus.entries.filter(TaskStatus::isFinal)
        final.map(TaskStatus::text) shouldBe listOf("completed", "failed", "cancelled")
        val open = TaskStatus.entries - final.toSet()
        open.map(TaskStatus::text) shouldBe listOf("working", "input_required")
    }
})
