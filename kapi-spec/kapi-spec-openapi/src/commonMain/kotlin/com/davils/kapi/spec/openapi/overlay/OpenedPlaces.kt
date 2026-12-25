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

package com.davils.kapi.spec.openapi.overlay

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.get
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kaml.document.pointer.at
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet

internal class OpenedPlaces(private val before: YamlNode, private val after: YamlNode) {
    fun of(removed: List<JsonPointer>): List<JsonPointer> {
        val seen = OrderedSet<String>()
        val places = removed.mapNotNull(::requirementOf).filter { place -> seen.add(place.text) }
        return places.filter(::isOpened)
    }

    private fun requirementOf(removed: JsonPointer): JsonPointer? {
        val tokens = removed.tokens
        val end = tokens.indices.firstOrNull { index -> tokens[index] == Keys.SECURITY && isOwner(tokens.take(index)) }
        return end?.let { index -> JsonPointer.of(tokens.take(index + 1)) }
    }

    private fun isOwner(owner: List<String>): Boolean {
        val isAdditional = owner.getOrNull(owner.size - 2) == Keys.ADDITIONAL_OPERATIONS
        return owner.isEmpty() || owner.last() in methods || isAdditional
    }

    private fun isOpened(place: JsonPointer): Boolean {
        val owner = place.parent?.let(after::at)
        return owner != null && isProtected(before, place) && !isProtected(after, place)
    }

    private fun isProtected(root: YamlNode, place: JsonPointer): Boolean {
        val requirements = (root.at(place) ?: root[Keys.SECURITY]) as? YamlNode.Sequence
        val alternatives = requirements?.items.orEmpty()
        return alternatives.isNotEmpty() && alternatives.none(::admitsEveryone)
    }

    private fun admitsEveryone(alternative: YamlNode): Boolean {
        val mapping = alternative as? YamlNode.Mapping
        return mapping?.run { entries.isEmpty() } == true
    }

    private companion object {
        val methods: Set<String> = setOf(
            Keys.GET,
            Keys.PUT,
            Keys.POST,
            Keys.DELETE,
            Keys.OPTIONS,
            Keys.HEAD,
            Keys.PATCH,
            Keys.TRACE,
            Keys.QUERY,
        )
    }
}
