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

package com.davils.kapi.mcp.testing.internal

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class SharedTest : FunSpec({
    test("a change that somebody overtakes is made again on what they left") {
        val shared = Shared(listOf("a"))
        val seen = mutableListOf<List<String>>()
        shared.change { known ->
            seen += known
            if (seen.size == 1) shared.change { earlier -> earlier + "b" }
            known + "c"
        }

        seen shouldBe listOf(listOf("a"), listOf("a", "b"))
        shared.value shouldBe listOf("a", "b", "c")
        shared.exchange(emptyList()) shouldBe listOf("a", "b", "c")
        shared.value shouldBe emptyList()
    }
})
