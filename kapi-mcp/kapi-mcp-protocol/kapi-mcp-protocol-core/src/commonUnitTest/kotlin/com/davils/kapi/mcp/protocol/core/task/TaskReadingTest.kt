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

import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.failureOrNull
import com.davils.kore.core.outcome.getOrNull
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val moment: Instant = Instant.parse("2026-12-31T10:00:00Z")

class TaskReadingTest : FunSpec({
    test("a task reads as it was written") {
        val note = TaskNote(
            id = "a",
            status = TaskStatus.Working,
            createdAt = moment,
            updatedAt = moment + 1.seconds,
            timeToLive = 60.seconds,
            pollInterval = 2.seconds,
            detail = objectOf("""{"statusMessage":"half"}"""),
        )
        val read = TaskJson.read(TaskJson.created(note)).getOrNull()
        read?.let(TaskJson::write) shouldBe TaskJson.write(note)
    }

    test("a task needs an id and a status, and not to know the time") {
        val table = mapOf(
            """{"status":"working"}""" to "taskId must be a string",
            """{"taskId":"a"}""" to "status must be a string",
            """{"taskId":"a","status":"asleep"}""" to "status must be one of the protocol",
        )
        table.forEach { [text, problem] -> TaskJson.read(objectOf(text)).failureOrNull() shouldBe problem }
        val said = objectOf("""{"taskId":"a","status":"failed","createdAt":"yesterday"}""")
        val timeless = TaskJson.read(said).getOrNull()
        val times = listOf(timeless?.createdAt, timeless?.updatedAt)
        times shouldBe List(2) { Instant.fromEpochMilliseconds(0) }
        listOf(timeless?.timeToLive, timeless?.pollInterval) shouldBe listOf(null, null)
    }

    test("a task that ended has its outcome") {
        val table = mapOf(
            """"result":{"a":1}""" to Outcome.Success(objectOf("""{"a":1}""")),
            """"error":{"code":-5,"message":"no","data":"b"}""" to
                Outcome.Failure(ProtocolFailure(code = -5, message = "no", data = JsonPrimitive("b"))),
            """"error":{"code":"b"}""" to Outcome.Failure(ProtocolFailure.INTERNAL),
            """"error":{"code":-5,"message":1}""" to Outcome.Failure(ProtocolFailure.INTERNAL),
            """"error":1""" to Outcome.Failure(ProtocolFailure.INTERNAL),
            """"result":1""" to null,
            """"statusMessage":"b"""" to null,
        )
        table.forEach { [member, outcome] ->
            val note = TaskJson.read(objectOf("""{"taskId":"a","status":"completed",$member}""")).getOrNull()
            note?.let(TaskJson::outcomeOf) shouldBe outcome
        }
    }
})
