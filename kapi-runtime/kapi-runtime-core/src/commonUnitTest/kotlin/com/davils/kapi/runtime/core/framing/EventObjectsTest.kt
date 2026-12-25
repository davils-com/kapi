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

package com.davils.kapi.runtime.core.framing

import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json

private const val RETRY: Long = 1_000L

class EventObjectsTest : FunSpec({
    test("the object of an event is written as the fields of the event") {
        val item = Json.parseToJsonElement("""{"event":"added","data":"a\nb","id":"7","retry":1000}""")
        val event = EventObjects.eventOf(item)

        event shouldBe ServerSentEvent(data = "a\nb", type = "added", id = "7", retry = RETRY)
        EventObjects.objectsOf(event) shouldBe listOf(item)
    }

    test("a field that is absent or null is left out, and a structure in data is its JSON") {
        val absent = Json.parseToJsonElement("""{"event":null,"other":1}""")
        val structured = Json.parseToJsonElement("""{"data":{"a":1}}""")

        EventObjects.eventOf(absent) shouldBe ServerSentEvent(data = "")
        EventObjects.eventOf(structured) shouldBe ServerSentEvent(data = """{"a":1}""")
    }

    test("an event of the type message may name its type or not") {
        val objects = EventObjects.objectsOf(ServerSentEvent(data = "x")).map { item -> item.toString() }

        objects shouldBe listOf("""{"data":"x"}""", """{"event":"message","data":"x"}""")
    }

    test("what is no object, and a type with a line break, are refused") {
        listOf("[]", """{"event":"a\nb","data":"x"}""").forEach { text ->
            shouldThrow<IllegalArgumentException> { EventObjects.eventOf(Json.parseToJsonElement(text)) }
        }
    }
})
