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

package com.davils.kapi.mcp.core.completion

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList

/**
 * Suggested values. Immutable.
 *
 * @param values the suggestions, best first, at most [ContributionLimits.MAX_SUGGESTIONS]; [of] takes more.
 * @property total how many suggestions there are at all, or `null` if unknown.
 * @property hasMore whether there are more than [values].
 * @throws IllegalArgumentException if [values] holds too many.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class Completion(values: List<String>, public val total: Int? = null, public val hasMore: Boolean = false) {
    /**
     * The suggestions, best first.
     *
     * @since 2.3.0
     */
    public val values: List<String> = values.immutableList()

    init {
        require(this.values.size <= ContributionLimits.MAX_SUGGESTIONS) {
            "A completion holds at most ${ContributionLimits.MAX_SUGGESTIONS} values"
        }
    }

    /**
     * Compares the suggestions.
     *
     * @param other the object to compare with.
     * @return whether [other] holds the same suggestions.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean =
        other is Completion && values == other.values && total == other.total && hasMore == other.hasMore

    /**
     * Returns the hash code of the suggestions.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = listOf(values, total, hasMore).hashCode()

    /**
     * Shows how many suggestions there are.
     *
     * @return the completion as text.
     * @since 2.3.0
     */
    override fun toString(): String = "Completion(${values.size} values, total=${total ?: "none"}, hasMore=$hasMore)"

    /**
     * Makes completions.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * No suggestion.
         *
         * @since 2.3.0
         */
        public val NONE: Completion = Completion(emptyList())

        /**
         * Returns the first suggestions of [all] and says how many there are.
         *
         * @param all every suggestion, best first.
         * @return the completion.
         * @since 2.3.0
         */
        public fun of(all: List<String>): Completion {
            val first = all.take(ContributionLimits.MAX_SUGGESTIONS)
            return Completion(values = first, total = all.size, hasMore = all.size > first.size)
        }
    }
}
