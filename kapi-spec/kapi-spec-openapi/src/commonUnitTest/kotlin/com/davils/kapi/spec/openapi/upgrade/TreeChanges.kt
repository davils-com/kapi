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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.withEntries
import com.davils.kaml.core.node.withItems
import com.davils.kaml.core.node.yamlMapping
import com.davils.kaml.core.node.yamlScalar
import com.davils.kaml.core.node.yamlSequence

private const val CHANCES: Int = 24

internal class TreeChanges(private val choices: Choices, private val root: YamlNode.Mapping) {
    private val parts: List<YamlNode> = partsOf(root)

    private val names: List<String> = parts.filterIsInstance<YamlNode.Mapping>().flatMap { mapping ->
        mapping.entries.mapNotNull(Trees::keyOf)
    }

    private val wrong: List<YamlNode> = listOf(
        yamlScalar(true),
        yamlScalar("true"),
        yamlScalar(1),
        yamlSequence(emptyList()),
        yamlMapping(emptyList()),
    )

    private val values: List<YamlNode> = parts + wrong

    fun changed(): YamlNode.Mapping = root.withEntries(
        root.entries.map { entry ->
            val isVersion = Trees.keyOf(entry) == "swagger"
            entry.takeIf { isVersion } ?: YamlEntry(key = entry.key, value = changed(entry.value))
        },
    )

    private fun changed(node: YamlNode): YamlNode {
        val replacement = choices.of(values).takeIf { isChosen() }
        return replacement ?: when (node) {
            is YamlNode.Scalar -> node
            is YamlNode.Sequence -> sequence(node)
            is YamlNode.Mapping -> mapping(node)
        }
    }

    private fun sequence(node: YamlNode.Sequence): YamlNode {
        val items = node.items.map(::changed)
        val repeated = items.filter { isChosen() }
        return node.withItems(items + repeated)
    }

    private fun mapping(node: YamlNode.Mapping): YamlNode {
        val chosen = names.filter { isChosen() }
        val added = chosen.map { name -> YamlEntry(key = yamlScalar(name), value = choices.of(values)) }
        val kept = node.entries.map { entry -> YamlEntry(key = entry.key, value = changed(entry.value)) }
        val distinct = (added.take(1) + kept).distinctBy(Trees::keyOf)
        return node.withEntries(distinct)
    }

    private fun isChosen(): Boolean = choices.next(CHANCES) == 0

    private fun partsOf(node: YamlNode): List<YamlNode> {
        val below = when (node) {
            is YamlNode.Scalar -> emptyList()
            is YamlNode.Sequence -> node.items.flatMap(::partsOf)
            is YamlNode.Mapping -> node.entries.flatMap { entry -> partsOf(entry.value) }
        }
        return below + node
    }
}
