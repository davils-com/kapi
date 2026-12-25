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
import com.davils.kaml.core.node.boolean
import com.davils.kaml.core.node.string
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal

internal class SchemaUpgrade(
    private val budget: WorkBudget,
    private val moved: (String) -> String = ReferenceUpgrade::upgraded,
) {
    private val upgrading = DeepRecursiveFunction<YamlNode, YamlNode> { node -> schema(node) }

    fun upgraded(node: YamlNode): YamlNode = upgrading(node)

    private suspend fun DeepRecursiveScope<YamlNode, YamlNode>.schema(node: YamlNode): YamlNode {
        val mapping = node as? YamlNode.Mapping ?: return node
        return schemaOf(mapping)
    }

    private suspend fun DeepRecursiveScope<YamlNode, YamlNode>.schemaOf(mapping: YamlNode.Mapping): YamlNode.Mapping {
        budget.spend(1L + mapping.entries.size)
        val entries = mapping.entries.mapNotNull { entry -> entryOf(entry) }
        val maximum = bounded(entries = entries, limit = Keys.MAXIMUM, exclusive = Keys.EXCLUSIVE_MAXIMUM)
        val bounded = bounded(entries = maximum, limit = Keys.MINIMUM, exclusive = Keys.EXCLUSIVE_MINIMUM)
        val schema = Trees.mappingAt(mapping, binary(mapping, bounded))
        val isNullable = Trees.isTrue(Trees.valueOf(mapping.entries, SwaggerKeys.NULLABLE))
        return schema.takeUnless { isNullable } ?: Nullability.nullable(schema)
    }

    private suspend fun DeepRecursiveScope<YamlNode, YamlNode>.entryOf(entry: YamlEntry): YamlEntry? {
        val key = Trees.keyOf(entry)
        val change = key?.let(changes::get)
        val upgraded = change?.let { kind -> YamlEntry(key = entry.key, value = changed(kind, entry.value)) } ?: entry
        val isApplied = key == SwaggerKeys.NULLABLE && entry.value.boolean() is Boolean
        return upgraded.takeUnless { isApplied }
    }

    private suspend fun DeepRecursiveScope<YamlNode, YamlNode>.changed(change: Change, value: YamlNode): YamlNode =
        when (change) {
            Change.Schema -> schemaOrItems(value)
            Change.Schemas -> each(value)
            Change.Properties -> properties(value)
            Change.Reference -> reference(value)
            Change.Discriminator -> discriminator(value)
            Change.Type -> type(value)
        }

    private suspend fun DeepRecursiveScope<YamlNode, YamlNode>.schemaOrItems(value: YamlNode): YamlNode {
        if (value is YamlNode.Sequence) return each(value)
        return callRecursive(value)
    }

    private suspend fun DeepRecursiveScope<YamlNode, YamlNode>.each(value: YamlNode): YamlNode {
        val sequence = value as? YamlNode.Sequence ?: return value
        return Trees.sequenceAt(sequence, sequence.items.map { item -> callRecursive(item) })
    }

    private suspend fun DeepRecursiveScope<YamlNode, YamlNode>.properties(value: YamlNode): YamlNode {
        val mapping = value as? YamlNode.Mapping ?: return value
        return Trees.mappingAt(mapping, mapping.entries.map { entry -> property(entry) })
    }

    private suspend fun DeepRecursiveScope<YamlNode, YamlNode>.property(entry: YamlEntry): YamlEntry {
        if (Trees.keyOf(entry) == null) return entry
        return YamlEntry(key = entry.key, value = callRecursive(entry.value))
    }

    private fun reference(value: YamlNode): YamlNode {
        val reference = value.string() ?: return value
        val upgraded = moved(reference)
        return value.takeIf { upgraded == reference } ?: Trees.textOf(upgraded)
    }

    private fun discriminator(value: YamlNode): YamlNode {
        val property = value.string() ?: return value
        return Trees.mappingOf(Trees.entries(Keys.PROPERTY_NAME to Trees.textOf(property)))
    }

    private fun type(value: YamlNode): YamlNode {
        if (value.string() != SwaggerKeys.FILE) return value
        return Trees.textOf(SwaggerKeys.STRING)
    }

    private fun binary(original: YamlNode.Mapping, entries: List<YamlEntry>): List<YamlEntry> {
        val isFile = Trees.valueOf(original.entries, Keys.TYPE).string() == SwaggerKeys.FILE
        val hasFormat = Trees.valueOf(original.entries, Keys.FORMAT) != null
        if (!isFile || hasFormat) return entries
        return entries + Trees.entry(Keys.FORMAT, Trees.textOf(SwaggerKeys.BINARY))
    }

    private fun bounded(entries: List<YamlEntry>, limit: String, exclusive: String): List<YamlEntry> {
        val isExclusive = Trees.valueOf(entries, exclusive).boolean() ?: return entries
        val bound = Trees.valueOf(entries, limit)?.takeIf { isExclusive }
        val replacement = bound?.let { value -> Trees.entry(exclusive, value) }
        val removed = setOfNotNull(exclusive, limit.takeIf { replacement != null })
        val kept = entries.filterNot { entry -> Trees.keyOf(entry) in removed }
        return kept + listOfNotNull(replacement)
    }

    private enum class Change { Schema, Schemas, Properties, Reference, Discriminator, Type }

    private companion object {
        val changes: Map<String, Change> = buildMap {
            listOf(Keys.ADDITIONAL_PROPERTIES, Keys.NOT, Keys.ITEMS).forEach { key -> put(key, Change.Schema) }
            listOf(Keys.ALL_OF, Keys.ANY_OF, Keys.ONE_OF).forEach { key -> put(key, Change.Schemas) }
            put(Keys.PROPERTIES, Change.Properties)
            put(Keys.REFERENCE, Change.Reference)
            put(Keys.DISCRIMINATOR, Change.Discriminator)
            put(Keys.TYPE, Change.Type)
        }
    }
}
