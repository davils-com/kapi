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

private val removal: Pair<Impact, Impact> = Impact.Breaking to Impact.NonBreaking

private val addition: Pair<Impact, Impact> = Impact.NonBreaking to Impact.NonBreaking

private const val OPTIONAL: String = "property-optional"

internal class ObjectRules(private val chain: (SchemaView) -> List<SchemaView>) {
    private val everything: SchemaView = FixedSchemaView(location = null, isAccepting = true)

    suspend fun DeepRecursiveScope<Pairing, Unit>.compare(pairing: Pairing) {
        val baseline = pairing.baseline
        val candidate = pairing.candidate
        val names = baseline.properties.size + candidate.properties.size
        val required = baseline.required.size + candidate.required.size
        val dependent = countOf(baseline) + countOf(candidate)
        val isWithin = pairing.log.steps(
            count = names.toLong() + required + dependent,
            baseline = baseline.location,
            candidate = candidate.location,
        )
        if (!isWithin) return
        properties(pairing)
        dependencies(pairing)
        additional(pairing)
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.properties(pairing: Pairing) {
        val old = pairing.baseline.properties
        val new = pairing.candidate.properties
        val before = OrderedSet(pairing.baseline.required)
        val after = OrderedSet(pairing.candidate.required)
        old.forEach { [name, schema] ->
            if (name !in new) removed(pairing = pairing, name = name, schema = schema, isRequired = name in before)
        }
        new.forEach { [name, schema] ->
            val isRequired = name in after && name !in before
            if (name !in old) added(pairing = pairing, name = name, schema = schema, isRequired = isRequired)
        }
        old.forEach { [name, schema] ->
            val found = new[name] ?: return@forEach
            val property = Property(name = name, isRequiredBefore = name in before, isRequiredAfter = name in after)
            common(pairing = pairing, property = property, baseline = schema, candidate = found)
        }
        val needed = after.filterNot { name -> name in before || name in new }
        needed.forEach { name -> required(pairing = pairing, name = name) }
        val dropped = before.filterNot { name -> name in after || name in old }
        dropped.forEach { name -> optional(pairing = pairing, name = name) }
    }

    private fun removed(pairing: Pairing, name: String, schema: SchemaView, isRequired: Boolean) {
        if (isIgnored(pairing.direction, schema)) return
        val isProbing = pairing.scope.isProbing
        val isFree = pairing.candidate.properties.isEmpty() && !isClosed(pairing.candidate)
        val isFreed = isProbing && isFree
        val isMissed = isFreed || (isRequired && (isProbing || pairing.direction == Direction.Request))
        val missed = pairing.widened.takeIf { isMissed } ?: addition
        val refused = pairing.narrowed.takeIf { isClosed(pairing.candidate) } ?: addition
        val lost = addition.takeIf { isProbing } ?: removal
        val impacts = union(first = union(first = lost, second = missed), second = refused)
        report(pairing = pairing, rule = "property-removed", impacts = impacts, name = name, what = "removed")
    }

    private fun added(pairing: Pairing, name: String, schema: SchemaView, isRequired: Boolean) {
        if (isIgnored(pairing.direction, schema)) return
        val rule = "required-property-added".takeIf { isRequired } ?: "property-added"
        val isDescribed = pairing.scope.isProbing && pairing.baseline.properties.isEmpty()
        val isNarrowed = isRequired || (isDescribed && !isClosed(pairing.baseline))
        val needed = pairing.narrowed.takeIf { isNarrowed } ?: addition
        val refused = pairing.widened.takeIf { isClosed(pairing.baseline) } ?: addition
        val what = "added as required".takeIf { isRequired } ?: "added"
        val impacts = union(first = needed, second = refused)
        report(pairing = pairing, rule = rule, impacts = impacts, name = name, what = what)
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.common(
        pairing: Pairing,
        property: Property,
        baseline: SchemaView,
        candidate: SchemaView,
    ) {
        val [name, isRequiredBefore, isRequiredAfter] = property
        val isVisibleBefore = !isIgnored(pairing.direction, baseline)
        val isVisibleAfter = !isIgnored(pairing.direction, candidate)
        if (!isVisibleBefore) added(pairing = pairing, name = name, schema = candidate, isRequired = isRequiredAfter)
        if (!isVisibleAfter) removed(pairing = pairing, name = name, schema = baseline, isRequired = isRequiredBefore)
        if (!isVisibleBefore || !isVisibleAfter) return
        if (isRequiredAfter && !isRequiredBefore) required(pairing = pairing, name = name)
        if (isRequiredBefore && !isRequiredAfter) optional(pairing = pairing, name = name)
        callRecursive(pairing.child(baseline = baseline, candidate = candidate))
    }

    private fun required(pairing: Pairing, name: String) {
        val impacts = pairing.narrowed
        report(pairing = pairing, rule = "property-required", impacts = impacts, name = name, what = "required")
    }

    private fun optional(pairing: Pairing, name: String) {
        val isIgnored = pairing.candidate.properties[name]?.let { schema -> isIgnored(pairing.direction, schema) }
        if (isIgnored == true) return
        report(pairing = pairing, rule = OPTIONAL, impacts = pairing.widened, name = name, what = "optional")
    }

    private fun dependencies(pairing: Pairing) {
        val before = pairing.baseline.dependentRequired
        val after = pairing.candidate.dependentRequired
        missing(from = before, within = after).forEach { name ->
            val message = "An object ${pairing.label} no longer needs other properties beside ${SafeText.quoted(name)}"
            pairing.report(rule = "dependent-required", impacts = pairing.widened, message = message)
        }
        missing(from = after, within = before).forEach { name ->
            val message = "An object ${pairing.label} needs other properties beside ${SafeText.quoted(name)}"
            pairing.report(rule = "dependent-required", impacts = pairing.narrowed, message = message)
        }
    }

    private fun missing(from: Map<String, List<String>>, within: Map<String, List<String>>): List<String> {
        val lost = from.filter { [name, needed] ->
            val others = OrderedSet(within[name].orEmpty())
            needed.any { other -> other !in others }
        }
        return lost.keys.toList()
    }

    private suspend fun DeepRecursiveScope<Pairing, Unit>.additional(pairing: Pairing) {
        val before = pairing.baseline.additionalProperties
        val after = pairing.candidate.additionalProperties
        val isClosedBefore = isClosed(pairing.baseline)
        val isClosedAfter = isClosed(pairing.candidate)
        if (isClosedAfter && !isClosedBefore) {
            val message = "An object ${pairing.label} no longer allows properties it does not name"
            pairing.report(rule = "additional-properties", impacts = pairing.narrowed, message = message)
        }
        if (isClosedBefore && !isClosedAfter) {
            val message = "An object ${pairing.label} now allows properties it does not name"
            pairing.report(rule = "additional-properties", impacts = pairing.widened, message = message)
        }
        val isDescribed = before != null || after != null
        if (isClosedBefore || isClosedAfter || !isDescribed) return
        callRecursive(pairing.child(baseline = before ?: everything, candidate = after ?: everything))
    }

    private fun isClosed(view: SchemaView): Boolean = view.additionalProperties?.isAccepting == false

    private fun countOf(view: SchemaView): Int = view.dependentRequired.values.sumOf { names -> 1 + names.size }

    private fun isIgnored(direction: Direction, schema: SchemaView): Boolean {
        val views = chain(schema)
        return when (direction) {
            Direction.Request -> views.any(SchemaView::isReadOnly)
            Direction.Response -> views.any(SchemaView::isWriteOnly)
        }
    }

    private fun union(first: Pair<Impact, Impact>, second: Pair<Impact, Impact>): Pair<Impact, Impact> =
        minOf(a = first.first, b = second.first) to minOf(a = first.second, b = second.second)

    private fun report(pairing: Pairing, rule: String, impacts: Pair<Impact, Impact>, name: String, what: String) {
        val message = "The property ${SafeText.quoted(name)} of an object ${pairing.label} is $what"
        pairing.report(rule = rule, impacts = impacts, message = message)
    }

    private data class Property(val name: String, val isRequiredBefore: Boolean, val isRequiredAfter: Boolean)
}
