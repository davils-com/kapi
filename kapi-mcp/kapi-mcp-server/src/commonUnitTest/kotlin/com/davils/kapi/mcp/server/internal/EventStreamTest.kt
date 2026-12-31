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

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val NUMBER: Int = 3

private const val KEPT: Int = 2

private const val LAST: Int = 3

private val empty: JsonObject = JsonObject(emptyMap())

private val answer: Message = Message.Answer(JsonPrimitive(1), Outcome.Success(empty))

private fun note(name: String): Message = Message.Notification(method = name, params = empty)

private fun idOf(position: Int): String = EventIds.of(NUMBER, position)

private suspend fun idsAfter(stream: EventStream, position: Int): List<String?> {
    val messages = stream.after(position).toList()
    return messages.map(Outgoing::id)
}

private fun streamOf(vararg messages: Message): EventStream {
    val stream = EventStream(number = NUMBER, maxEvents = KEPT)
    messages.forEach(stream::append)
    return stream
}

class EventStreamTest : FunSpec({
    test("a stream ends with its answer") {
        val stream = streamOf(note("a"), answer)
        stream.isEnded shouldBe true
        stream.position shouldBe 2
        idsAfter(stream, position = 0) shouldBe listOf(idOf(1), idOf(2))
        idsAfter(stream, position = 1) shouldBe listOf(idOf(2))
        idsAfter(stream, position = 2) shouldBe emptyList()
    }

    test("a stream keeps its last events and knows which") {
        val stream = streamOf(note("a"), note("b"), note("c"))
        (-1..LAST + 1).filter(stream::isKept) shouldBe (1..LAST).toList()
        stream.isEnded shouldBe false
        stream.end()
        idsAfter(stream, position = 0) shouldBe listOf(idOf(2), idOf(LAST))
        val kept = stream.after(0).toList()
        stream.length shouldBe kept.sumOf { message -> message.text.length }
    }

    test("a message after the answer changes nothing about the end") {
        streamOf(answer, note("late")).isEnded shouldBe true
    }

    test("a stream without events knows its beginning alone") {
        val stream = streamOf()
        (-1..1).filter(stream::isKept) shouldBe listOf(0)
        stream.opening.id shouldBe idOf(0)
        stream.length shouldBe 0
    }
})
