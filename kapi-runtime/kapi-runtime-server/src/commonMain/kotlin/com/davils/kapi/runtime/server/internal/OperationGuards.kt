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

import com.davils.kapi.runtime.server.operation.Operation
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.updateAndFetch

internal class OperationGuards(private val create: (Operation) -> OperationGuard) {
    @OptIn(ExperimentalAtomicApi::class)
    private val guards = AtomicReference<Map<Operation, OperationGuard>>(emptyMap())

    @OptIn(ExperimentalAtomicApi::class)
    fun of(operation: Operation): OperationGuard = guards.load()[operation] ?: added(operation)

    @OptIn(ExperimentalAtomicApi::class)
    private fun added(operation: Operation): OperationGuard {
        val all = guards.updateAndFetch { before ->
            before + (operation to (before[operation] ?: create(operation)))
        }
        return all.getValue(operation)
    }
}
