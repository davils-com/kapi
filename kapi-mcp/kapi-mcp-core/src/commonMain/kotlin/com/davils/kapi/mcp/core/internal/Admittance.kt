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

import com.davils.kapi.mcp.core.catalog.CatalogLimits
import com.davils.kapi.mcp.core.catalog.CatalogRefusal
import com.davils.kapi.mcp.core.catalog.Offer

internal class Admittance(private val limits: CatalogLimits) {
    fun refusalOf(state: CatalogState): CatalogRefusal? =
        sizeRefusalOf(state) ?: nameRefusalOf(state) ?: collisionOf(state)

    private fun sizeRefusalOf(state: CatalogState): CatalogRefusal? {
        val sizes = listOf(
            limits::maxContributions to state.registrations,
            limits::maxTools to state.tools,
            limits::maxResources to state.resources,
            limits::maxTemplates to state.templates,
            limits::maxPrompts to state.prompts,
        )
        val exceeded = sizes.firstOrNull { [limit, entries] -> entries.size > limit.get() }
        return exceeded?.let { [limit, _] -> CatalogRefusal.Full(limit.name) }
    }

    private fun nameRefusalOf(state: CatalogState): CatalogRefusal? {
        val names = state.snapshot.run { tools + prompts }.map(Offer<*>::name)
        val long = names.filter { name -> name.length > limits.maxNameLength }
        return long.takeIf(List<String>::isNotEmpty)?.let { found ->
            CatalogRefusal.NameTooLong(found, limits.maxNameLength)
        }
    }

    private fun collisionOf(state: CatalogState): CatalogRefusal? {
        val lists = state.snapshot.run { listOf(tools, resources, templates, prompts) }
        val taken = lists.flatMap(::repeatedOf)
        return taken.takeIf(List<String>::isNotEmpty)?.let(CatalogRefusal::NameTaken)
    }

    private fun repeatedOf(offers: List<Offer<*>>): List<String> {
        val pairs = offers.zipWithNext().filter { [first, second] -> first.name == second.name }
        return pairs.map { [first, _] -> first.name }.distinct()
    }
}
