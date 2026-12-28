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

package com.davils.kapi.runtime.server.internal

import kotlinx.serialization.Serializable

private val places: IntRange = 2..3

@Serializable
internal class DocumentOperation(private val place: List<String>, val uses: List<String>) {
    init {
        require(place.size in places) { "The place of an operation is its path and its method" }
    }

    val path: String get() = place.first()

    val member: String get() = place[1]

    val additional: String? get() = place.getOrNull(2)
}
