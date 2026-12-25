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

internal class Pairing(
    val baseline: SchemaView,
    val candidate: SchemaView,
    val direction: Direction,
    val depth: Int,
    val scope: PairingScope,
    val isUnwrapped: Boolean = false,
    private val parent: Pairing? = null,
) {
    val log: ChangeLog get() = scope.log

    val label: String get() = direction.label

    val narrowed: Pair<Impact, Impact> get() = direction.narrowed

    val widened: Pair<Impact, Impact> get() = direction.widened

    private val key: ChangeKey
        get() = ChangeKey(
            text = "$direction|${scope.isJudged}",
            baseline = baseline.location,
            candidate = candidate.location,
        )

    fun child(baseline: SchemaView, candidate: SchemaView): Pairing =
        next(baseline = baseline, candidate = candidate, depth = depth + 1, scope = scope)

    fun unjudged(baseline: SchemaView, candidate: SchemaView): Pairing = next(
        baseline = baseline,
        candidate = candidate,
        depth = depth + 1,
        scope = PairingScope(
            log = log,
            visited = scope.visited,
            isJudged = false,
            isProbing = scope.isProbing,
        ),
    )

    fun resolved(baseline: SchemaView, candidate: SchemaView): Pairing =
        next(baseline = baseline, candidate = candidate, depth = depth, scope = scope)

    fun unwrapped(baseline: SchemaView, candidate: SchemaView): Pairing = Pairing(
        baseline = baseline,
        candidate = candidate,
        direction = direction,
        depth = depth + 1,
        scope = scope,
        isUnwrapped = true,
        parent = this,
    )

    fun probing(log: ChangeLog): Pairing {
        val above = generateSequence(parent, Pairing::parent)
        val keys = above.map(Pairing::key).filter(ChangeKey::isPlaced)
        val open = OrderedSet(keys.asIterable())
        val probed = PairingScope(log = log, visited = open, isProbing = true)
        return next(baseline = baseline, candidate = candidate, depth = depth, scope = probed)
    }

    fun isFirstVisit(): Boolean {
        val place = key
        return !place.isPlaced || scope.visited.add(place)
    }

    fun impactsOf(isAdded: Boolean, isRemoved: Boolean): Pair<Impact, Impact> {
        if (isAdded) return narrowed
        return widened.takeIf { isRemoved } ?: (Impact.Breaking to Impact.Breaking)
    }

    fun report(rule: String, impacts: Pair<Impact, Impact>, message: String) {
        val isInforming = impacts.first == Impact.Info
        val known = impacts.takeIf { scope.isJudged || isInforming }
        log.report(
            rule = rule,
            impacts = known ?: (Impact.Breaking to Impact.Breaking),
            message = message,
            baseline = baseline.location,
            candidate = candidate.location,
        )
    }

    fun incomplete(message: String) {
        log.incomplete(message = message, baseline = baseline.location, candidate = candidate.location)
    }

    private fun next(baseline: SchemaView, candidate: SchemaView, depth: Int, scope: PairingScope): Pairing = Pairing(
        baseline = baseline,
        candidate = candidate,
        direction = direction,
        depth = depth,
        scope = scope,
        parent = this,
    )
}
