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

package com.davils.kapi.spec.asyncapi.compatibility

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal class AllowedValues(before: List<String>, after: List<String>) {
    private val old: Set<String> = OrderedSet(before)

    private val new: Set<String> = OrderedSet(after)

    val isNarrowed: Boolean = isMissing(from = old, within = new)

    val isWidened: Boolean = isMissing(from = new, within = old)

    val isSame: Boolean get() = !isNarrowed && !isWidened

    private fun isMissing(from: Set<String>, within: Set<String>): Boolean =
        within.isNotEmpty() && (from.isEmpty() || from.any { value -> value !in within })
}
