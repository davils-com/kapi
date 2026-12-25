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

internal class Verdict(val isNarrowed: Boolean, val isWidened: Boolean) {
    val isSame: Boolean get() = !isNarrowed && !isWidened

    fun impactsOf(direction: Direction): Pair<Impact, Impact> {
        val changed = (Impact.Breaking to Impact.Breaking).takeIf { isNarrowed && isWidened }
        return changed ?: direction.narrowed.takeIf { isNarrowed } ?: direction.widened
    }

    companion object {
        fun of(changes: List<Change>, direction: Direction): Verdict {
            val isBreakingClients = changes.any { change -> change.client == Impact.Breaking }
            val isBreakingProviders = changes.any { change -> change.provider == Impact.Breaking }
            return when (direction) {
                Direction.Request -> Verdict(isNarrowed = isBreakingClients, isWidened = isBreakingProviders)
                Direction.Response -> Verdict(isNarrowed = isBreakingProviders, isWidened = isBreakingClients)
            }
        }
    }
}
