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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.kapi.runtime.server.internal

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.concurrent.atomics.minusAssign

internal class ChannelSlots(private val most: Int) {
    private val taken: AtomicInt = AtomicInt(0)

    val isFull: Boolean get() = taken.load() >= most

    suspend fun within(refused: suspend () -> Unit, block: suspend () -> Unit) {
        val isGranted = taken.incrementAndFetch() <= most
        try {
            if (isGranted) block()
            if (!isGranted) refused()
        } finally {
            taken -= 1
        }
    }
}
