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

internal class Ledger(private val maximum: Int) {
    private val recorded: MutableList<Change> = mutableListOf()

    private val seen: OrderedSet<ChangeKey> = OrderedSet()

    private val incompletes: OrderedSet<String> = OrderedSet()

    val changes: List<Change> get() = recorded

    var dropped: Int = 0
        private set

    fun record(change: Change) {
        val key = ChangeKey(
            text = "${change.code}|${change.client}|${change.provider}|${change.message}",
            baseline = change.baseline,
            candidate = change.candidate,
        )
        val isFull = recorded.size >= maximum
        if (isFull) dropped += 1
        if (!isFull && seen.add(key)) recorded += change
    }

    fun isNewGap(message: String): Boolean = incompletes.add(message)
}
