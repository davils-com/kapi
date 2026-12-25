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

package com.davils.kapi.spec.core.policy

import com.davils.kore.core.annotation.DavilsInternal

private const val STEPS_PER_ALIAS: Long = 16L

private const val STEPS_PER_CHARACTER: Long = 4L

private const val CHARACTERS_PER_STEP: Int = 16

/**
 * The work one reading may do after its documents are parsed, in steps: reading, upgrading or checking one node is one
 * step, and handling a text again one more per 16 characters.
 *
 * What a reading may do grows with what it read and with nothing else: every character of a document that is
 * [granted][grant] to the budget allows four steps, on top of 16 steps for each of the
 * [ReadLimits.maximumAliasExpansion] nodes aliases may expand to. A document that is twice as long may therefore cost
 * twice the work, and one whose parts multiply each other ends the reading instead of occupying it. A budget is not
 * safe to share between threads.
 *
 * @param allowed the steps the budget starts with.
 * @since 2.1.0
 */
@DavilsInternal
public class WorkBudget(private var allowed: Long) {
    private var spent: Long = 0L

    /**
     * The steps that are left.
     *
     * @since 2.1.0
     */
    public val remaining: Long get() = (allowed - spent).coerceAtLeast(0L)

    /**
     * Creates the budget of a reading within [limits], before any document is granted to it.
     *
     * @param limits the limits of the reading.
     * @since 2.1.0
     */
    public constructor(limits: ReadLimits) : this(limits.maximumAliasExpansion * STEPS_PER_ALIAS)

    /**
     * Allows the work a document of [length] characters may cause.
     *
     * @param length the length of the text of the document.
     * @since 2.1.0
     */
    public fun grant(length: Int) {
        allowed += length * STEPS_PER_CHARACTER
    }

    /**
     * Spends [steps].
     *
     * @param steps the number of steps.
     * @throws WorkExhaustedException if the budget has fewer steps left; every later call throws as well.
     * @since 2.1.0
     */
    public fun spend(steps: Long = 1L) {
        spent += steps
        if (spent > allowed) {
            throw WorkExhaustedException(
                "The reading stopped after $allowed steps, more than documents of this size may cause",
            )
        }
    }

    /**
     * Spends the steps of handling a text of [length] characters: one, and one more per 16 characters.
     *
     * @param length the length of the text.
     * @throws WorkExhaustedException if the budget has fewer steps left.
     * @since 2.1.0
     */
    public fun spendText(length: Int) {
        spend(1L + length / CHARACTERS_PER_STEP)
    }
}
