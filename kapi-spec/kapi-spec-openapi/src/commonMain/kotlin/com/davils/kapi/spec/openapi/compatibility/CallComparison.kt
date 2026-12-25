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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal class CallComparison(private val pending: ArrayDeque<Call>) {
    private val visited: OrderedSet<Visit> = OrderedSet()

    fun compareAll() {
        while (pending.isNotEmpty()) compare(pending.removeFirst())
    }

    private fun compare(call: Call) {
        val limit = call.context.maximumDepth
        if (call.depth > limit) {
            val message = "Callbacks are nested deeper than $limit levels"
            return call.context.incomplete(message = message, before = null, after = null)
        }
        val [old, new] = call.items
        call.context.spend(old.size + new.size)
        old.forEach { [name, item] -> if (name !in new) removed(call = call, name = shown(name), element = item) }
        new.forEach { [name, item] -> if (name !in old) added(call = call, name = shown(name), element = item) }
        old.forEach { [name, item] ->
            new[name]?.let { found -> items(call = call, name = name, items = Both(before = item, after = found)) }
        }
    }

    private fun items(call: Call, name: String, items: Both<PathItem>) {
        val before = PathTargets.resolved(item = items.before, side = call.context.baseline)
        val after = PathTargets.resolved(item = items.after, side = call.context.candidate)
        if (before == null || after == null) return
        val paths = Both(before = pathOf(name, before), after = pathOf(name, after))
        val old = PathTargets.operationsOf(before)
        val new = PathTargets.operationsOf(after)
        old.forEach { [method, operation] ->
            val label = "$method ${shown(name)}"
            val found = new[method]
            if (found == null) removed(call = call, name = label, element = operation)
            found?.let { candidate ->
                val operations = Both(before = operation, after = candidate)
                operation(call = call, label = label, paths = paths, operations = operations)
            }
        }
        new.forEach { [method, operation] ->
            if (method !in old) added(call = call, name = "$method ${shown(name)}", element = operation)
        }
    }

    private fun operation(call: Call, label: String, paths: Both<Path>, operations: Both<Operation>) {
        val visit = visitOf(call.context, operations)
        val isKnown = visit?.let { found -> !visited.add(found) } == true
        if (isKnown) return
        val comparison = OperationComparison(context = call.context.reversed, calls = pending, depth = call.depth)
        comparison.compare(name = "${call.kind.label} $label${call.name}", paths = paths, operations = operations)
    }

    private fun removed(call: Call, name: String, element: Element) {
        call.context.report(
            rule = call.kind.removed,
            impacts = clientBreaking,
            message = "The ${call.kind.label} $name${call.name} is removed",
            before = element,
            after = null,
        )
    }

    private fun added(call: Call, name: String, element: Element) {
        call.context.report(
            rule = call.kind.added,
            impacts = providerBreaking,
            message = "The ${call.kind.label} $name${call.name} is added",
            before = null,
            after = element,
        )
    }

    private fun pathOf(name: String, item: PathItem): Path = Path(label = name, parameters = emptyList(), item = item)

    private fun visitOf(context: Context, operations: Both<Operation>): Visit? {
        val before = operations.before.location ?: return null
        val after = operations.after.location
        return after?.let { place ->
            Visit(before = targetOf(before), after = targetOf(place), isReversed = context.isReversed)
        }
    }

    private fun targetOf(location: Location): Target = Target(location.document, location.pointer)

    private data class Visit(val before: Target, val after: Target, val isReversed: Boolean) : Comparable<Visit> {
        override fun compareTo(other: Visit): Int =
            compareValuesBy(a = this, b = other, Visit::before, Visit::after, Visit::isReversed)
    }
}
