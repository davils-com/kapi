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

package com.davils.kapi.runtime.server.internal

import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class OccurrenceTableTest : FunSpec({
    test("counts every key on its own") {
        val table = OccurrenceTable()

        List(size = 3) { table.of("failure", "listPets").next() } shouldBe listOf(1L, 2L, 0L)
        table.of("failure", "addPet").next() shouldBe 1L
    }

    test("counts what no longer has room together, so names cannot fill the memory") {
        val table = OccurrenceTable()
        repeat(MOST_COUNTERS) { index -> table.of("code", index.toString()) }

        table.of("late").next() shouldBe 1L
        table.of("later").next() shouldBe 2L
        table.of("code", "0").next() shouldBe 1L
    }
})
