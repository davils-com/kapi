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

import com.davils.kapi.spec.core.collection.groupByKeyed
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

/**
 * Matches the alternatives of two versions, such as those of a security requirement, so that every alternative that is
 * gone or new is seen, also when several of them share a name.
 *
 * Alternatives with the same [identity] are equal. Of the others, a name that is left once on each side is one
 * alternative that changed; every other alternative is removed or added.
 *
 * @param T the type of an alternative.
 * @param baseline the alternatives of the baseline.
 * @param candidate the alternatives of the candidate.
 * @param identity tells everything that makes two alternatives equal.
 * @param name tells what two versions of one alternative have in common.
 * @since 2.1.0
 */
@DavilsInternal
public class AlternativeMatching<T : Any>(
    baseline: List<T>,
    candidate: List<T>,
    identity: (T) -> String,
    name: (T) -> String,
) {
    private val before: Map<String, List<T>> =
        unmatched(alternatives = baseline, others = candidate, identity = identity).groupByKeyed(name)

    private val after: Map<String, List<T>> =
        unmatched(alternatives = candidate, others = baseline, identity = identity).groupByKeyed(name)

    /**
     * The alternatives that changed, each as it was and as it is.
     *
     * @since 2.1.0
     */
    public val changed: List<Pair<T, T>> = before.keys.mapNotNull(::changeOf)

    /**
     * The alternatives the candidate no longer has.
     *
     * @since 2.1.0
     */
    public val removed: List<T> = before.filterKeys { key -> changeOf(key) == null }.values.flatten()

    /**
     * The alternatives only the candidate has.
     *
     * @since 2.1.0
     */
    public val added: List<T> = after.filterKeys { key -> changeOf(key) == null }.values.flatten()

    private fun changeOf(key: String): Pair<T, T>? {
        val old = before[key]?.singleOrNull() ?: return null
        return after[key]?.singleOrNull()?.let { new -> old to new }
    }

    private fun unmatched(alternatives: List<T>, others: List<T>, identity: (T) -> String): List<T> {
        val known = OrderedSet(others.map(identity))
        val seen = OrderedSet<String>()
        return alternatives.filter { alternative ->
            val key = identity(alternative)
            key !in known && seen.add(key)
        }
    }
}
