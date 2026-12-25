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

package com.davils.kapi.spec.core.model

import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.diagnostic.Place
import com.davils.kapi.spec.core.diagnostic.PlaceKey
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kore.core.annotation.DavilsInternal

/**
 * The elements of a reading by the place they were written at, so that a place that several references lead to is read
 * and checked once.
 *
 * Every question costs `O(d log n)` for a place of depth `d` and builds no text of a pointer. An index is not safe to
 * share between threads.
 *
 * @param budget what the reading may do; every element visited or added spends one step.
 * @since 2.1.0
 */
@DavilsInternal
public class ElementIndex(private val budget: WorkBudget) {
    private val elements: KeyedMap<PlaceKey, Element> = KeyedMap()

    /**
     * Adds [element] unless an element of the same place is known.
     *
     * @param element the element; one without a location is never known.
     * @return `true` if no element of the place was known.
     * @since 2.1.0
     */
    public fun add(element: Element): Boolean {
        budget.spend()
        val key = element.location?.let(::keyOf) ?: return true
        val isNew = key !in elements
        if (isNew) elements[key] = element
        return isNew
    }

    /**
     * Returns the element written at [place] of [document].
     *
     * @param document the document.
     * @param place the place in it.
     * @return the element, or `null` if none was added.
     * @since 2.1.0
     */
    public fun find(document: DocumentUri, place: Place): Element? = elements[PlaceKey(document, place)]

    /**
     * Adds [root] and every element below it, depth first in the order of their fields, and goes below no element it
     * has already visited.
     *
     * @param root the element to start at.
     * @return the first element of every place, in that order.
     * @since 2.1.0
     */
    public fun distinct(root: Element): List<Element> {
        val found = mutableListOf<Element>()
        val pending = ArrayDeque(listOf(root))
        while (pending.isNotEmpty()) {
            val next = pending.removeLast()
            val known = knownAt(next)
            if (add(next)) found += next
            if (known !== next) pending.addAll(next.children.asReversed())
        }
        return found
    }

    private fun knownAt(element: Element): Element? = element.location?.let { place -> elements[keyOf(place)] }

    private fun keyOf(location: Location): PlaceKey = PlaceKey(location.document, location.place)
}
