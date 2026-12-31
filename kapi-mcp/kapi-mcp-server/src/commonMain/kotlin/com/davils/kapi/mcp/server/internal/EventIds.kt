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

package com.davils.kapi.mcp.server.internal

internal object EventIds {
    private const val SEPARATOR: Char = '-'

    fun of(stream: Int, position: Int): String = "$stream$SEPARATOR$position"

    fun read(id: String): Pair<Int, Int>? {
        val stream = id.substringBefore(SEPARATOR).toIntOrNull()
        val position = id.substringAfter(SEPARATOR, "").toIntOrNull()
        if (stream == null || position == null) return null
        return stream to position
    }
}
