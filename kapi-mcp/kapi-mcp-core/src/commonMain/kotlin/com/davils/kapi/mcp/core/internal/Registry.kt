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

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.catalog.CatalogRefusal
import com.davils.kapi.mcp.core.catalog.CatalogSettings
import com.davils.kapi.mcp.core.catalog.CatalogSnapshot
import com.davils.kapi.mcp.core.catalog.SchemaCompiler
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map

internal class Registry(
    schemas: SchemaCompiler,
    private val settings: CatalogSettings,
    private val telemetry: CatalogTelemetry,
) {
    private val binder: Binder = Binder(schemas, settings)

    private val admittance: Admittance = Admittance(settings.limits)

    private val current: MutableStateFlow<CatalogState> = MutableStateFlow(CatalogState(emptyList(), settings.naming))

    val states: Flow<CatalogState> = current

    val state: CatalogState get() = current.value

    val snapshots: Flow<CatalogSnapshot> = current.map { state -> state.snapshot }

    fun add(contribution: Contribution, isReplacing: Boolean): Outcome<Unit, CatalogRefusal> =
        when (val bound = binder.bind(contribution)) {
            is Outcome.Failure -> bound
            is Outcome.Success -> put(bound.value, isReplacing)
        }

    suspend fun drain(namespaces: Set<String>) {
        val leaving = registrationsOf(namespaces)
        leaving.forEach { registration -> registration.gate.close() }
        leaving.forEach { registration -> registration.gate.awaitIdle() }
    }

    fun resume(namespaces: Set<String>) {
        registrationsOf(namespaces).forEach { registration -> registration.gate.reopen() }
    }

    fun remove(namespaces: Set<String>) {
        val before = current.getAndUpdate { state ->
            val staying = state.registrations.filterNot { registration -> registration.namespace in namespaces }
            CatalogState(staying, settings.naming, state.isClosed)
        }
        withdraw(before.registrations.filter { registration -> registration.namespace in namespaces })
    }

    fun close() {
        val before = current.getAndUpdate { CatalogState(emptyList(), settings.naming, isClosed = true) }
        withdraw(before.registrations)
    }

    private fun put(added: Registration, isReplacing: Boolean): Outcome<Unit, CatalogRefusal> {
        var refusal: CatalogRefusal? = null
        val before = current.getAndUpdate { state ->
            val next = stateWith(state, added)
            refusal = refusalOf(state, next, added.takeUnless { isReplacing })
            next.takeIf { refusal == null } ?: state
        }
        return refusal?.let { found -> Outcome.Failure(found) } ?: added(before, added)
    }

    private fun added(before: CatalogState, added: Registration): Outcome<Unit, CatalogRefusal> {
        val isReplacement = before.registrations.any { registration -> registration.namespace == added.namespace }
        telemetry.added(added.namespace, isReplacement)
        return Outcome.Success(Unit)
    }

    private fun stateWith(current: CatalogState, added: Registration): CatalogState {
        val others = current.registrations.filterNot { registration -> registration.namespace == added.namespace }
        return CatalogState(others + added, settings.naming)
    }

    private fun refusalOf(current: CatalogState, next: CatalogState, added: Registration?): CatalogRefusal? {
        if (current.isClosed) return CatalogRefusal.Closed
        val taken = current.registrations.firstOrNull { registration -> registration.namespace == added?.namespace }
        return taken?.let { found -> CatalogRefusal.NamespaceTaken(found.namespace) } ?: admittance.refusalOf(next)
    }

    private fun withdraw(registrations: List<Registration>) {
        registrations.forEach { registration ->
            registration.gate.withdraw()
            telemetry.removed(registration.namespace)
        }
    }

    private fun registrationsOf(namespaces: Set<String>): List<Registration> =
        state.registrations.filter { registration -> registration.namespace in namespaces }
}
