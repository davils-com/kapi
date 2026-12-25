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
import com.davils.kore.core.collection.OrderedSet
import com.davils.kore.core.text.SafeText

private const val INCOMPLETE: String = "incomplete"

internal object UnjudgedRules {
    suspend fun DeepRecursiveScope<Pairing, Unit>.compare(pairing: Pairing) {
        details(pairing)
        val before = pairing.baseline.conditions
        val after = pairing.candidate.conditions
        val keywords = OrderedSet(before.keys + after.keys)
        val isWithin = pairing.log.steps(
            count = keywords.size.toLong(),
            baseline = pairing.baseline.location,
            candidate = pairing.candidate.location,
        )
        if (!isWithin) return
        keywords.forEach { keyword ->
            val old = before[keyword]
            val new = after[keyword]
            if (old == null || new == null) changed(pairing, keyword)
            if (old != null && new != null) callRecursive(pairing.unjudged(baseline = old, candidate = new))
        }
    }

    private fun details(pairing: Pairing) {
        val before = pairing.baseline.details
        val after = pairing.candidate.details
        val keywords = OrderedSet(before.keys + after.keys)
        keywords.filter { keyword -> before[keyword] != after[keyword] }.forEach { keyword ->
            changed(pairing, keyword)
        }
    }

    private fun changed(pairing: Pairing, keyword: String) {
        val name = SafeText.quoted(keyword)
        val message = "The $name of a schema ${pairing.label} changes, which the comparison does not judge"
        pairing.report(rule = INCOMPLETE, impacts = Impact.Breaking to Impact.Breaking, message = message)
    }
}
