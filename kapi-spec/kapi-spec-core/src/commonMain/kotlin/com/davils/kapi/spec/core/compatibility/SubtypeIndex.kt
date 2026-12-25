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

package com.davils.kapi.spec.core.compatibility

import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.collection.groupByKeyed
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.diagnostic.PlaceKey
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

/**
 * Finds the schemas a `discriminator` tells apart among the schemas of the components of a document: those the schema
 * lists as alternatives and those that extend it through `allOf`, also through another schema.
 *
 * An index is built once per document, on first use, and is not safe to share between threads.
 *
 * @param components the schemas of the components, by their name.
 * @param log counts the steps of the search.
 * @since 2.1.0
 */
@DavilsInternal
public class SubtypeIndex(private val components: Map<String, SchemaView>, private val log: ChangeLog) {
    private val names: Map<PlaceKey, List<Extension>> by lazy {
        val placed = components.mapNotNull { [name, view] -> extensionOf(name = name, view = view, base = view) }
        placed.groupByKeyed(Extension::base)
    }

    private val extensions: Map<PlaceKey, List<Extension>> by lazy {
        val found = components.flatMap { [name, view] ->
            val bases = view.allOf.mapNotNull(SchemaView::target)
            bases.mapNotNull { base -> extensionOf(name = name, view = view, base = base) }
        }
        found.groupByKeyed(Extension::base)
    }

    /**
     * Returns the schemas [view] is told apart into, by the value that names each of them.
     *
     * @param view a schema with a discriminator.
     * @param mapped the schemas the discriminator names itself; a component among them is not named again.
     * @return the schemas of [mapped] and the other subtypes by the name of their component.
     * @since 2.1.0
     */
    public fun of(view: SchemaView, mapped: Map<String, SchemaView>): Map<String, SchemaView> {
        val known = OrderedSet(mapped.values.mapNotNull(::keyOf))
        val found = KeyedMap<String, SchemaView>()
        mapped.forEach { [value, schema] -> found[value] = schema }
        val alternatives = (view.oneOf + view.anyOf).mapNotNull(SchemaView::target)
        val listed = alternatives.flatMap { schema -> foundIn(names, schema) }
        val implicit = (listed + extending(view)).filterNot { extension -> keyOf(extension.view) in known }
        implicit.filterNot { extension -> extension.name in found }.forEach { extension ->
            found[extension.name] = extension.view
        }
        log.spend(1L + found.size)
        return found
    }

    private fun extending(view: SchemaView): List<Extension> {
        val seen = OrderedSet<String>()
        val found = mutableListOf<Extension>()
        val pending = ArrayDeque(listOf(view))
        while (pending.isNotEmpty()) {
            val direct = foundIn(extensions, pending.removeFirst())
            log.spend(1L + direct.size)
            val new = direct.filter { extension -> seen.add(extension.name) }
            found += new
            pending += new.map(Extension::view)
        }
        return found
    }

    private fun foundIn(index: Map<PlaceKey, List<Extension>>, view: SchemaView): List<Extension> {
        val key = keyOf(view)
        return key?.let(index::get).orEmpty()
    }

    private fun extensionOf(name: String, view: SchemaView, base: SchemaView): Extension? =
        keyOf(base)?.let { key -> Extension(name = name, view = view, base = key) }

    private fun keyOf(view: SchemaView): PlaceKey? = view.location?.let(::placeOf)

    private fun placeOf(location: Location): PlaceKey = PlaceKey(location.document, location.place)

    private data class Extension(val name: String, val view: SchemaView, val base: PlaceKey)
}
