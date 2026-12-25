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

package com.davils.kapi.runtime.testing.internal

internal data class PathMatch(
    val template: String,
    val parameters: List<Pair<String, String>>,
    val raw: List<Pair<String, String>>,
    val closeness: List<Int>,
) {
    companion object {
        val closest: Comparator<PathMatch> = Comparator { first, second ->
            val ordered = first.closeness.zip(second.closeness) { left, right -> left.compareTo(right) }
            ordered.firstOrNull { order -> order != 0 } ?: 0
        }
    }
}
