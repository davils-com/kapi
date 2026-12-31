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

package com.davils.kapi.mcp.client.pin

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.update

/**
 * Keeps what was approved in memory, until the application ends. Safe to share between connections.
 *
 * @since 2.3.0
 */
@OptIn(ExperimentalAtomicApi::class)
public class MemoryPinStore : PinStore {
    private val books: AtomicReference<Map<String, PinBook>> = AtomicReference(emptyMap())

    override suspend fun load(server: String): PinBook? = books.load()[server]

    override suspend fun save(server: String, book: PinBook) {
        books.update { known -> known + (server to book) }
    }

    override fun toString(): String = "MemoryPinStore(${books.load().size} servers)"
}
