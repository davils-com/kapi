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

package com.davils.kapi.runtime.core.log

import com.davils.kore.core.annotation.DavilsInternal
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private const val NONE: Long = 0L

/**
 * Counts the occurrences of something a caller, a peer or a server can repeat, such as a refused call, and tells which
 * of them are written to the log: the first, the second, the fourth, the eighth and so on, so a flood writes a number
 * of records that grows with the logarithm of its size. The count never starts again.
 *
 * It is safe to use from several threads.
 *
 * @since 2.0.0
 */
@DavilsInternal
public class Occurrences {
    private val count: AtomicLong = AtomicLong(NONE)

    /**
     * Counts one more occurrence.
     *
     * @return the number of occurrences so far if this one is written to the log, a power of two, or 0 otherwise.
     * @since 2.0.0
     */
    public fun next(): Long {
        val current = count.addAndFetch(1L)
        val isReported = current.and(current - 1L) == NONE
        if (isReported) return current
        return NONE
    }
}
