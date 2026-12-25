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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.log.Occurrences
import com.davils.kore.core.annotation.DavilsInternal
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.updateAndFetch

internal const val MOST_COUNTERS: Int = 1_000

internal class OccurrenceTable {
    private val counters: AtomicReference<Map<List<String>, Occurrences>> = AtomicReference(emptyMap())

    private val others: Occurrences = Occurrences()

    fun of(vararg key: String): Occurrences {
        val name = key.toList()
        return counters.load()[name] ?: added(name)
    }

    private fun added(name: List<String>): Occurrences {
        val fresh = Occurrences()
        val all = counters.updateAndFetch { found ->
            val isFull = name in found || found.size >= MOST_COUNTERS
            found.takeIf { isFull } ?: (found + (name to fresh))
        }
        return all[name] ?: others
    }
}
