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

package com.davils.kapi.mcp.client.process.fixture

import com.davils.kapi.mcp.client.LineReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

internal class Heard(private val isBroken: Boolean = false) : LineReceiver {
    private val messages: MutableStateFlow<List<String>> = MutableStateFlow(emptyList())

    private val ends: MutableStateFlow<Int> = MutableStateFlow(0)

    override suspend fun receive(message: String) {
        messages.update { known -> known + message }
        check(!isBroken) { "broken" }
    }

    override suspend fun ended() {
        ends.update { count -> count + 1 }
    }

    suspend fun messages(count: Int): List<String> = messages.first { known -> known.size >= count }

    suspend fun end(): Int = ends.first { count -> count > 0 }
}
