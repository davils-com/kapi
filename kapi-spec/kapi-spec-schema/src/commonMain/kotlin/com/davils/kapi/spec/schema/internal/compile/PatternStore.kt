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

package com.davils.kapi.spec.schema.internal.compile

import com.davils.kapi.spec.schema.SchemaLimits
import com.davils.kapi.spec.schema.internal.Patterns
import com.davils.kapi.spec.schema.internal.SchemaPattern
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap

private const val STATES_PER_PROPERTY: Long = 512L
private val propertyEscape: Pair<Char, Char> = '\\' to 'p'

internal class PatternStore(private val limits: SchemaLimits) {
    private val known = OrderedMap<String, List<SchemaPattern>>()

    private var states: Long = 0L

    val isExhausted: Boolean get() = states > limits.maximumPatternStates

    fun find(source: String): SchemaPattern? {
        val found = known[source] ?: compiled(source).also { patterns -> known[source] = patterns }
        return found.firstOrNull()
    }

    private fun compiled(source: String): List<SchemaPattern> {
        if (source.length > limits.maximumPatternLength) return emptyList()
        val pairs = source.lowercase().zipWithNext()
        states += STATES_PER_PROPERTY * pairs.count { pair -> pair == propertyEscape }
        val pattern = source.takeUnless { isExhausted }?.let(::pattern)
        states += pattern?.states ?: 0L
        return listOfNotNull(pattern)
    }

    private fun pattern(source: String): SchemaPattern? = Patterns.compile(
        source = source,
        maximumSourceLength = limits.maximumPatternLength,
        maximumInputLength = limits.maximumStringLength,
    )
}
