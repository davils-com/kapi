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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.openapi

import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.path.PathItemBuilder
import com.davils.kapi.spec.openapi.validation.keyOf
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

private const val CHARACTERS_PER_STEP: Int = 16

internal object PathItems {
    fun chain(document: Document, item: PathItem): List<PathItem> {
        val chain = mutableListOf(item)
        val passed = OrderedSet<Target>()
        var next = item.reference
        while (next != null && passed.add(next.target)) {
            val found = targetOf(document, next)
            found?.let(chain::add)
            next = found?.reference
        }
        return chain
    }

    fun isCyclic(document: Document, chain: List<PathItem>): Boolean {
        val last = chain.last().reference
        return last != null && targetOf(document, last) != null
    }

    fun effective(document: Document, chain: List<PathItem>): PathItem =
        chain.reduceRight { own, target -> merged(document = document, own = own, target = target) }

    fun stepsOf(document: Document, chain: List<PathItem>): Long =
        chain.withIndex().sumOf { [index, item] -> (index + 1L) * (fieldsOf(item) + namesOf(document, item)) }

    private fun namesOf(document: Document, item: PathItem): Long = item.parameters.sumOf { parameter ->
        val name = document.resolve(parameter)?.name.orEmpty()
        (name.length / CHARACTERS_PER_STEP).toLong()
    }

    private fun fieldsOf(item: PathItem): Int {
        val operations = item.operations.size + item.additionalOperations.size
        return operations + item.servers.size + item.parameters.size + item.extensions.entries.size
    }

    private fun targetOf(document: Document, reference: Reference): PathItem? = document.resolve(reference) as? PathItem

    private fun merged(document: Document, own: PathItem, target: PathItem): PathItem {
        val operations = target.operations + own.operations
        val builder = PathItemBuilder()
        builder.location = own.location
        builder.summary = own.summary ?: target.summary
        builder.description = own.description ?: target.description
        builder.adopt(target.extensions)
        builder.adopt(own.extensions)
        val ordered = operations.entries.sortedBy { [method, _] -> method.ordinal }
        ordered.forEach { [method, operation] -> builder.operations[method] = operation }
        builder.additionalOperations.putAll(target.additionalOperations + own.additionalOperations)
        builder.servers.addAll(own.servers.ifEmpty { target.servers })
        builder.parameters.addAll(parameters(document = document, own = own.parameters, target = target.parameters))
        return builder.build()
    }

    private fun parameters(
        document: Document,
        own: List<Referable<Parameter>>,
        target: List<Referable<Parameter>>,
    ): List<Referable<Parameter>> {
        val resolved = own.mapNotNull { parameter -> document.resolve(parameter) }
        val overridden = OrderedSet(resolved.map(::keyOf))
        val inherited = target.filterNot { parameter ->
            document.resolve(parameter)?.let { found -> keyOf(found) in overridden } == true
        }
        return inherited + own
    }
}
