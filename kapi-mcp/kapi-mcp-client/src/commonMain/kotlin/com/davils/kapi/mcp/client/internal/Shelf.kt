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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.flatMap
import com.davils.kore.core.outcome.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

@OptIn(ExperimentalAtomicApi::class)
internal class Shelf<D : Any>(private val source: Source<D>, private val lister: Lister) {
    private val turn: Mutex = Mutex()

    private val held: AtomicReference<Stock<D>?> = AtomicReference(null)

    private val expirations: AtomicInt = AtomicInt(0)

    suspend fun all(): Outcome<List<D>, RemoteFailure> = fresh().map { stock -> stock.entries.values.toList() }

    suspend fun find(name: String): Outcome<D, RemoteFailure> {
        val known = held.load()?.takeIf { stock -> stock.knows(name) } ?: return fresh().flatMap { stock ->
            stock.find(name)
        }
        return known.find(name)
    }

    fun knownOrNull(name: String): D? {
        val stock = held.load() ?: return null
        return stock.entries[name]
    }

    fun expire() {
        val _ = expirations.incrementAndFetch()
        held.store(null)
    }

    private suspend fun fresh(): Outcome<Stock<D>, RemoteFailure> {
        val seen = held.load()
        val fresh = seen?.takeIf(Stock<D>::isFresh) ?: return turn.withLock { renewed(seen) }
        return Outcome.Success(fresh)
    }

    private suspend fun renewed(seen: Stock<D>?): Outcome<Stock<D>, RemoteFailure> {
        val listed = held.load()?.takeIf { stock -> stock !== seen } ?: return listed()
        return Outcome.Success(listed)
    }

    private suspend fun listed(): Outcome<Stock<D>, RemoteFailure> {
        val expired = expirations.load()
        val outcome = lister.list(source)
        if (outcome is Outcome.Success) held.store(outcome.value)
        if (expirations.load() != expired) held.store(null)
        return outcome
    }
}
