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

package com.davils.kapi.spec.openapi.fixture

import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.yamlMapping
import com.davils.kaml.core.node.yamlScalar
import com.davils.kapi.spec.core.policy.ReadLimits
import com.davils.kapi.spec.openapi.Reading

internal const val HARD_DEPTH: Int = ReadLimits.HARD_DEPTH

private const val SCHEMA_LEVEL: Int = 5

private const val PAIRED_SCHEMA_LEVEL: Int = 6

private const val EXTENSION_LEVEL: Int = 2

private const val CALLBACK_LEVEL: Int = 4

private const val LEVELS_PER_CALLBACK: Int = 4

private const val EXTENSION_LEVELS: Int = HARD_DEPTH - EXTENSION_LEVEL

private const val SCHEMA_LEVELS: Int = HARD_DEPTH - SCHEMA_LEVEL

private const val PAIRED_SCHEMA_LEVELS: Int = (HARD_DEPTH - PAIRED_SCHEMA_LEVEL) / 2

internal const val CALLBACK_LEVELS: Int = (HARD_DEPTH - CALLBACK_LEVEL) / LEVELS_PER_CALLBACK

internal val schemasAtHardDepth: List<List<String>> = listOf(
    nested(open = "{type: array, items: ", leaf = "{type: string}", close = "}", levels = SCHEMA_LEVELS),
    nested(
        open = "{type: object, properties: {p: ",
        leaf = "{not: {type: string}}",
        close = "}}",
        levels = PAIRED_SCHEMA_LEVELS,
    ),
    nested(open = "{allOf: [", leaf = "{not: {type: string}}", close = "]}", levels = PAIRED_SCHEMA_LEVELS),
    nested(open = "{not: ", leaf = "{type: string}", close = "}", levels = SCHEMA_LEVELS),
).map(::componentSchema)

internal val valuesAtHardDepth: List<List<String>> = listOf(
    listOf(EMPTY_PATHS, "x-deep: " + nested(open = "[", leaf = "1", close = "]", levels = EXTENSION_LEVELS)),
    componentSchema("{example: " + nested(open = "[", leaf = "1", close = "]", levels = SCHEMA_LEVELS) + "}"),
)

internal val callbacksAtHardDepth: List<String> = listOf(
    "paths:",
    "  /hooks: " +
        nested(
            open = "{get: {callbacks: {c: {x: ",
            leaf = "{summary: Deep}",
            close = "}}}}",
            levels = CALLBACK_LEVELS,
        ),
)

internal suspend fun readingAtHardDepth(lines: List<String>): Reading =
    reading(head31 + lines) { limits { maximumDepth = HARD_DEPTH } }

internal fun nested(open: String, leaf: String, close: String, levels: Int): String =
    open.repeat(levels) + leaf + close.repeat(levels)

internal fun nestedNode(levels: Int, key: String, leaf: YamlNode): YamlNode {
    var node = leaf
    repeat(levels) { node = yamlMapping(listOf(YamlEntry(key = yamlScalar(key), value = node))) }
    return node
}

internal fun depthOf(root: YamlNode): Int {
    val pending = ArrayDeque(listOf(root to 1))
    var deepest = 0
    while (pending.isNotEmpty()) {
        val [node, depth] = pending.removeLast()
        deepest = maxOf(a = deepest, b = depth)
        childrenOf(node).forEach { child -> pending.addLast(child to depth + 1) }
    }
    return deepest
}

private fun componentSchema(schema: String): List<String> = listOf(
    EMPTY_PATHS,
    "components:",
    "  schemas:",
    "    Deep: $schema",
)

private fun childrenOf(node: YamlNode): List<YamlNode> = when (node) {
    is YamlNode.Mapping -> node.entries.map(YamlEntry::value)
    is YamlNode.Sequence -> node.items
    is YamlNode.Scalar -> emptyList()
}
