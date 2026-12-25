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

package com.davils.kapi.spec.openapi.upgrade

private const val FACTOR: Long = 6_364_136_223_846_793_005L
private const val INCREMENT: Long = 1_442_695_040_888_963_407L
private const val LOW_BITS: Int = 33

internal class Choices(seed: Int) {
    private var state: Long = seed.toLong()

    fun next(bound: Int): Int {
        state = state * FACTOR + INCREMENT
        return ((state ushr LOW_BITS) % bound).toInt()
    }

    fun <T> of(values: List<T>): T = values[next(values.size)]
}
