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

package com.davils.kapi.runtime.core.codec.internal.fixture

private const val PAIRS: Int = 13

private val pairs: List<String> = listOf("Aa", "BB")

internal class Colliding(val number: Int, private val onEquals: () -> Unit) : Comparable<Colliding> {
    override fun compareTo(other: Colliding): Int = number.compareTo(other.number)

    override fun equals(other: Any?): Boolean {
        onEquals()
        return other is Colliding && number == other.number
    }

    override fun hashCode(): Int = 1
}

internal fun collidingNames(count: Int): List<String> = List(count) { number ->
    List(PAIRS) { bit -> pairs[number shr bit and 1] }.joinToString("")
}
