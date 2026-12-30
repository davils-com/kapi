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

package com.davils.kapi.mcp.core.internal

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.selects.SelectClause1

internal class CallGate {
    private val flights: MutableStateFlow<Flights> = MutableStateFlow(Flights(isOpen = true, count = 0))

    private val left: CompletableDeferred<Unit> = CompletableDeferred()

    val onWithdrawn: SelectClause1<Unit> get() = left.onAwait

    val isWithdrawn: Boolean get() = left.isCompleted

    fun tryEnter(): Boolean {
        var isAdmitted = false
        flights.update { current ->
            isAdmitted = current.isOpen
            Flights(current.isOpen, current.count + 1.takeIf { isAdmitted }.orZero())
        }
        return isAdmitted
    }

    fun leave() {
        flights.update { current -> Flights(current.isOpen, current.count - 1) }
    }

    fun close() {
        flights.update { current -> Flights(isOpen = false, count = current.count) }
    }

    suspend fun awaitIdle() {
        flights.first { current -> current.isOpen || current.count == 0 }
    }

    fun reopen() {
        flights.update { current -> Flights(isOpen = !isWithdrawn, count = current.count) }
    }

    fun withdraw() {
        close()
        left.complete(Unit)
    }

    private fun Int?.orZero(): Int = this ?: 0
}
