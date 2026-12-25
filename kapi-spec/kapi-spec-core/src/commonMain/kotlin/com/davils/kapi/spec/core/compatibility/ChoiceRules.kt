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

internal class ChoiceRules(private val resolve: (SchemaView, Pairing) -> SchemaView?) {
    fun isJudged(pairing: Pairing): Boolean {
        val before = Constraints.choiceOf(pairing.baseline)
        val after = Constraints.choiceOf(pairing.candidate)
        val isSchema = Shape.of(pairing) == Shape.Keywords
        return isSchema && before?.keyword != after?.keyword
    }

    suspend fun DeepRecursiveScope<Pairing, Unit>.compare(pairing: Pairing) {
        val before = Constraints.choiceOf(pairing.baseline)
        val after = Constraints.choiceOf(pairing.candidate)
        val verdict = verdictOf(
            pairing = pairing,
            old = partsOf(view = pairing.baseline, choice = before, pairing = pairing),
            new = partsOf(view = pairing.candidate, choice = after, pairing = pairing),
        )
        val judged = Verdict(
            isNarrowed = verdict.isNarrowed || (before != null && after?.isExclusive == true),
            isWidened = verdict.isWidened || (after != null && before?.isExclusive == true),
        )
        if (judged.isSame) return
        val shown = "from ${before ?: SINGLE} to ${after ?: SINGLE}"
        pairing.report(
            rule = listOfNotNull(after, before).first().rule,
            impacts = judged.impactsOf(pairing.direction),
            message = "A schema ${pairing.label} changes $shown",
        )
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.verdictOf(
        pairing: Pairing,
        old: List<SchemaView>,
        new: List<SchemaView>,
    ): Verdict {
        val kept = BooleanArray(old.size)
        val known = BooleanArray(new.size)
        old.forEachIndexed { row, before ->
            new.forEachIndexed { column, after ->
                val verdict = probe(pairing.child(baseline = before, candidate = after))
                kept[row] = kept[row] || !verdict.isNarrowed
                known[column] = known[column] || !verdict.isWidened
            }
        }
        return Verdict(isNarrowed = kept.any { isKept -> !isKept }, isWidened = known.any { isKnown -> !isKnown })
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.probe(pairing: Pairing): Verdict {
        val log = pairing.log.probe()
        val isWithin = pairing.log.step(baseline = pairing.baseline.location, candidate = pairing.candidate.location)
        if (!isWithin) return Verdict(isNarrowed = true, isWidened = true)
        callRecursive(pairing.probing(log))
        return log.verdict(pairing.direction)
    }

    private fun partsOf(view: SchemaView, choice: Choice?, pairing: Pairing): List<SchemaView> {
        val schemas = choice?.schemas ?: listOf(view)
        return schemas.mapNotNull { schema -> resolve(schema, pairing) }.flatMap(TypedView::partsOf)
    }

    private companion object {
        const val SINGLE: String = "a schema without alternatives"
    }
}
