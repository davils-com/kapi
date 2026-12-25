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

package com.davils.kapi.spec.core.compatibility

import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

private fun matching(baseline: List<String>, candidate: List<String>): AlternativeMatching<String> =
    AlternativeMatching(
        baseline = baseline,
        candidate = candidate,
        identity = { text -> text },
        name = { text -> text.take(1) },
    )

class AlternativeMatchingTest : FunSpec({
    context("alternatives") {
        test("that are equal match in any order") {
            val matched = matching(baseline = listOf("a1", "b1"), candidate = listOf("b1", "a1", "a1"))

            matched.changed.shouldBeEmpty()
            matched.removed.shouldBeEmpty()
            matched.added.shouldBeEmpty()
        }

        test("with a name that is left once on both sides changed") {
            val matched = matching(baseline = listOf("a1", "a2"), candidate = listOf("a2", "a3"))

            matched.changed shouldBe listOf("a1" to "a3")
        }

        test("with a name that is left more often are removed and added one by one") {
            val matched = matching(baseline = listOf("a1", "a2", "b1"), candidate = listOf("a3", "c1"))

            matched.changed.shouldBeEmpty()
            matched.removed shouldBe listOf("a1", "a2", "b1")
            matched.added shouldBe listOf("a3", "c1")
        }
    }
})
