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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal

internal class SchemaReview(private val fields: FieldReview) {
    private val reviewing = DeepRecursiveFunction<Located, YamlNode> { place -> schema(place) }

    fun reviewed(place: Located): YamlNode = reviewing(place)

    private suspend fun DeepRecursiveScope<Located, YamlNode>.schema(place: Located): YamlNode {
        val reviewed = fields.reviewed(place, SwaggerShapes.schema)
        val mapping = reviewed.node as? YamlNode.Mapping ?: return reviewed.node
        val entries = mapping.entries.map { entry -> entryOf(entry, reviewed) }
        return Trees.mappingAt(mapping, entries)
    }

    private suspend fun DeepRecursiveScope<Located, YamlNode>.entryOf(entry: YamlEntry, parent: Located): YamlEntry {
        val key = Trees.keyOf(entry)?.takeIf { name -> name in nested } ?: return entry
        val place = Located(entry.value, parent.pointer.child(key))
        val value = when (val node = entry.value) {
            is YamlNode.Sequence -> Trees.sequenceAt(node, items(place))
            is YamlNode.Mapping -> mapping(place, isTable = key == Keys.PROPERTIES)
            is YamlNode.Scalar -> node
        }
        return YamlEntry(key = entry.key, value = value)
    }

    private suspend fun DeepRecursiveScope<Located, YamlNode>.mapping(place: Located, isTable: Boolean): YamlNode {
        if (isTable) return table(place)
        return callRecursive(place)
    }

    private suspend fun DeepRecursiveScope<Located, YamlNode>.items(place: Located): List<YamlNode> =
        Located.items(place.node, place.pointer).map { item -> callRecursive(item) }

    private suspend fun DeepRecursiveScope<Located, YamlNode>.table(place: Located): YamlNode {
        val entries = Trees.entriesOf(place.node).map { entry ->
            val name = Trees.keyOf(entry)
            val value = name?.let { key -> callRecursive(Located(entry.value, place.pointer.child(key))) }
            YamlEntry(key = entry.key, value = value ?: entry.value)
        }
        return Trees.mappingAt(place.node, entries)
    }

    private companion object {
        val nested: Set<String> = setOf(
            Keys.PROPERTIES,
            Keys.ADDITIONAL_PROPERTIES,
            Keys.ITEMS,
            Keys.NOT,
            Keys.ALL_OF,
            Keys.ANY_OF,
            Keys.ONE_OF,
        )
    }
}
