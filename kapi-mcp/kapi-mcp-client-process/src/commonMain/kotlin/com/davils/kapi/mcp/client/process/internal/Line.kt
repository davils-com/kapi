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

package com.davils.kapi.mcp.client.process.internal

import com.davils.kore.core.failure.isolated

internal class Line(private val bytes: ByteArray, val isCut: Boolean) {
    val isEmpty: Boolean get() = bytes.isEmpty()

    fun message(): String? {
        val text = isolated { bytes.decodeToString(throwOnInvalidSequence = true) }
        val message = text.getOrDefault("").trim()
        return message.ifEmpty { null }
    }

    fun text(): String = bytes.decodeToString().trimEnd('\r')
}
