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

package com.davils.kapi.runtime.core.wire

import com.davils.kapi.runtime.core.fixture.ClosedNote
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json

private val lenient: Json = Json { ignoreUnknownKeys = true }

class ClosedSerializerTest : FunSpec({
    test("a closed object is told the names it does not know, and only those") {
        val told = lenient.decodeFromString<ClosedNote>("""{"text":"a","id":1,"admin":true,"":2}""")
        val known = lenient.decodeFromString<ClosedNote>("""{"text":"a","id":1}""")

        told.text shouldBe "a"
        told.told() shouldBe setOf("admin", "")
        known.told() shouldBe emptySet()
    }

    test("a closed object in a list is told its own names") {
        val notes = lenient.decodeFromString<List<ClosedNote>>("""[{"text":"a"},{"text":"b","x":1}]""")

        notes.map(ClosedNote::told) shouldBe listOf(emptySet(), setOf("x"))
    }

    test("a closed object is written with the properties it knows") {
        val told = lenient.decodeFromString<ClosedNote>("""{"text":"a","admin":true}""")

        lenient.encodeToString(told) shouldBe """{"text":"a"}"""
    }
})
