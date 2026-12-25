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
import com.davils.kore.core.text.SafeText

internal object SubtypeRules {
    suspend fun DeepRecursiveScope<Pairing, Unit>.compare(pairing: Pairing) {
        val before = pairing.baseline.subtypes
        val after = pairing.candidate.subtypes
        val isTold = pairing.baseline.discriminator != null && pairing.candidate.discriminator != null
        val isWithin = pairing.log.steps(
            count = (before.size + after.size).toLong(),
            baseline = pairing.baseline.location,
            candidate = pairing.candidate.location,
        )
        if (!isTold || !isWithin) return
        before.keys.filterNot { name -> name in after }.forEach { name ->
            report(pairing = pairing, impacts = pairing.narrowed, name = name, what = "no longer names")
        }
        after.keys.filterNot { name -> name in before }.forEach { name ->
            report(pairing = pairing, impacts = pairing.widened, name = name, what = "now also names")
        }
        before.forEach { [name, schema] ->
            after[name]?.let { found -> callRecursive(pairing.child(baseline = schema, candidate = found)) }
        }
    }

    private fun report(pairing: Pairing, impacts: Pair<Impact, Impact>, name: String, what: String) {
        val message = "The discriminator of a schema ${pairing.label} $what a subtype ${SafeText.quoted(name)}"
        pairing.report(rule = "discriminator", impacts = impacts, message = message)
    }
}
