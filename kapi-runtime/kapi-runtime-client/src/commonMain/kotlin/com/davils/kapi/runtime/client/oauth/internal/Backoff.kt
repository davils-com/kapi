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

package com.davils.kapi.runtime.client.oauth.internal

import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val MOST_DOUBLINGS: Int = 4

private val first: Duration = 1.seconds

private val longest: Duration = 10.seconds

internal class Backoff(private val timeSource: TimeSource.WithComparableMarks) {
    private var failures: Int = 0

    private var passing: Int = 0

    private var until: ComparableTimeMark? = null

    fun isPausing(isHolding: Boolean): Boolean = (isHolding || passing > 1) && until?.hasPassedNow() == false

    fun failed(isPassing: Boolean) {
        failures += 1
        passing = (passing + 1).takeIf { isPassing } ?: 0
        val pause = first * (1 shl minOf(a = failures - 1, b = MOST_DOUBLINGS))
        until = timeSource.markNow() + minOf(a = pause, b = longest)
    }

    fun ended() {
        failures = 0
        passing = 0
        until = null
    }
}
