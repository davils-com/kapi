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

package com.davils.kapi.runtime.server.internal

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ChannelSlotsTest : FunSpec({
    test("a session beyond the most is refused, and a session that ends or fails gives its place back") {
        val slots = ChannelSlots(1)
        val seen = mutableListOf<String>()

        slots.within(refused = { seen += "refused first" }) {
            slots.isFull shouldBe true
            slots.within(refused = { seen += "refused second" }) { seen += "served second" }
            seen += "served first"
        }
        shouldThrow<IllegalStateException> { slots.within(refused = { }) { error("broken") } }

        slots.isFull shouldBe false
        slots.within(refused = { seen += "refused third" }) { seen += "served third" }
        seen shouldBe listOf("refused second", "served first", "served third")
    }
})
