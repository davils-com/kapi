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

import com.davils.kapi.runtime.core.pattern.Pattern
import com.davils.kapi.runtime.core.pattern.PatternCompilation
import com.davils.kapi.runtime.core.pattern.PatternLimits
import com.davils.kapi.runtime.core.pattern.patternLimits
import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kore.core.annotation.DavilsInternal

private const val STEPS_PER_STATE: Long = 4L

private const val STEPS_PER_PROPERTY: Long = 512L

private val propertyEscape: Pair<Char, Char> = '\\' to 'p'

/**
 * Tells the readers of API documents whether the patterns of their schemas can be matched, compiling every pattern
 * once however often a document repeats it.
 *
 * A pattern spends its length, the states it compiles to and the Unicode properties it names, so that a document
 * cannot turn a few characters per pattern into a long compilation of all of them. A review is not safe to share
 * between threads.
 *
 * @param maximumLength the longest pattern the reading accepts, in characters.
 * @param budget what the reading may do.
 * @since 2.1.0
 */
@DavilsInternal
public class PatternReview(
    maximumLength: Int,
    private val budget: WorkBudget,
) {
    private val limits: PatternLimits = patternLimits { maximumSourceLength = maximumLength }

    private val refusals: KeyedMap<String, List<PatternCompilation.Refused>> = KeyedMap()

    /**
     * Whether [pattern] is longer than the reading accepts.
     *
     * @param pattern the pattern as it was written.
     * @return `true` if it is too long to be compiled.
     * @since 2.1.0
     */
    public fun isTooLong(pattern: String): Boolean = pattern.length > limits.maximumSourceLength

    /**
     * Compiles [pattern] unless it is known, and returns why it cannot be used.
     *
     * @param pattern the pattern as it was written.
     * @return the refusal, or `null` for a pattern that values can be matched against.
     * @throws com.davils.kapi.spec.core.policy.WorkExhaustedException if the budget has too few steps left.
     * @since 2.1.0
     */
    public fun refusal(pattern: String): PatternCompilation.Refused? {
        budget.spendText(pattern.length)
        val found = refusals[pattern] ?: compiled(pattern).also { refused -> refusals[pattern] = refused }
        return found.firstOrNull()
    }

    private fun compiled(pattern: String): List<PatternCompilation.Refused> {
        val pairs = pattern.lowercase().zipWithNext()
        val properties = pairs.count { pair -> pair == propertyEscape }
        budget.spend(pattern.length + STEPS_PER_PROPERTY * properties)
        return when (val compilation = Pattern.compile(pattern, limits)) {
            is PatternCompilation.Compiled -> accepted(compilation.pattern)
            is PatternCompilation.Refused -> listOf(compilation)
        }
    }

    private fun accepted(pattern: Pattern): List<PatternCompilation.Refused> {
        budget.spend(STEPS_PER_STATE * pattern.states)
        return emptyList()
    }
}
