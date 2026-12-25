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

import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.diagnostic.PlaceKey
import com.davils.kore.core.annotation.DavilsInternal

private val places: Comparator<PlaceKey?> = nullsFirst(naturalOrder<PlaceKey>())

internal class ChangeKey(private val text: String, baseline: Location?, candidate: Location?) : Comparable<ChangeKey> {
    private val baseline: PlaceKey? = baseline?.let(::keyOf)

    private val candidate: PlaceKey? = candidate?.let(::keyOf)

    val isPlaced: Boolean get() = baseline != null && candidate != null

    override fun compareTo(other: ChangeKey): Int {
        val order = text.compareTo(other.text)
        val before = order.takeIf { found -> found != 0 } ?: places.compare(baseline, other.baseline)
        return before.takeIf { found -> found != 0 } ?: places.compare(candidate, other.candidate)
    }

    override fun equals(other: Any?): Boolean = other is ChangeKey && compareTo(other) == 0

    override fun hashCode(): Int = text.hashCode()

    override fun toString(): String = listOf(text, baseline, candidate).joinToString("|")

    private fun keyOf(location: Location): PlaceKey = PlaceKey(location.document, location.place)
}
