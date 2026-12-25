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

package com.davils.kapi.spec.schema

import com.davils.kapi.runtime.core.pattern.PatternRefusal
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.core.policy.WorkExhaustedException
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class PatternReviewTest : FunSpec({
    context("a pattern") {
        test("is accepted, refused or too long") {
            val review = PatternReview(maximumLength = 4, budget = WorkBudget(allowed = 1_000L))

            review.refusal("[a]").shouldBeNull()
            review.refusal("([")?.reason shouldBe PatternRefusal.Syntax
            review.isTooLong("abcd") shouldBe false
            review.isTooLong("abcde") shouldBe true
        }

        test("is compiled once however often it is asked for") {
            val budget = WorkBudget(allowed = 1_000L)
            val review = PatternReview(maximumLength = 16, budget = budget)
            review.refusal("[a-z]{4}").shouldBeNull()
            val before = budget.remaining

            review.refusal("[a-z]{4}").shouldBeNull()

            before - budget.remaining shouldBe 1L
        }

        test("spends the states it compiles to") {
            val review = PatternReview(maximumLength = 16, budget = WorkBudget(allowed = 100L))

            shouldThrow<WorkExhaustedException> { review.refusal("a{50}") }
        }

        test("spends more for a Unicode property than for a character") {
            val review = PatternReview(maximumLength = 16, budget = WorkBudget(allowed = 100L))

            shouldThrow<WorkExhaustedException> { review.refusal("\\p{L}") }
        }
    }
})
