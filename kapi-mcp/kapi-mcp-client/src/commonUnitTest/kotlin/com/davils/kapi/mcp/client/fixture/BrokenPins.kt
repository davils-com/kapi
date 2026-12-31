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

package com.davils.kapi.mcp.client.fixture

import com.davils.kapi.mcp.client.pin.PinBook
import com.davils.kapi.mcp.client.pin.PinStore

internal class BrokenPins(private val isReadable: Boolean) : PinStore {
    var saves: Int = 0
        private set

    override suspend fun load(server: String): PinBook? {
        check(isReadable) { "no" }
        return null
    }

    override suspend fun save(server: String, book: PinBook) {
        saves += 1
        error("full")
    }
}
