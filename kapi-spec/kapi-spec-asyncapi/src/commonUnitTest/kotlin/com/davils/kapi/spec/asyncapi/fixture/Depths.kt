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

package com.davils.kapi.spec.asyncapi.fixture

import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kapi.spec.asyncapi.Reading
import com.davils.kapi.spec.core.policy.ReadLimits

internal const val HARD_DEPTH: Int = ReadLimits.HARD_DEPTH

private const val SCHEMA_LEVEL: Int = 5

private const val FORMAT_LEVEL: Int = 6

private const val EXTENSION_LEVEL: Int = 2

private const val ARRAY: String = "{type: array, items: "

private const val STRING: String = "{type: string}"

private const val FORMAT: String = "'application/vnd.aai.asyncapi+json;version=3.0.0'"

internal val schemasAtHardDepth: List<List<String>> = listOf(
    componentSchema(nested(open = ARRAY, leaf = STRING, close = "}", levels = HARD_DEPTH - SCHEMA_LEVEL)),
    componentSchema(
        "{schemaFormat: $FORMAT, schema: " +
            nested(open = ARRAY, leaf = STRING, close = "}", levels = HARD_DEPTH - FORMAT_LEVEL) +
            "}",
    ),
)

internal val valueAtHardDepth: List<String> =
    listOf("x-deep: " + nested(open = "[", leaf = "1", close = "]", levels = HARD_DEPTH - EXTENSION_LEVEL))

internal suspend fun readingAtHardDepth(lines: List<String>): Reading =
    reading(head + lines) { limits { maximumDepth = HARD_DEPTH } }

internal fun nested(open: String, leaf: String, close: String, levels: Int): String =
    open.repeat(levels) + leaf + close.repeat(levels)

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

private fun componentSchema(schema: String): List<String> = listOf("components:", "  schemas:", "    Deep: $schema")

private fun childrenOf(node: YamlNode): List<YamlNode> = when (node) {
    is YamlNode.Mapping -> node.entries.map(YamlEntry::value)
    is YamlNode.Sequence -> node.items
    is YamlNode.Scalar -> emptyList()
}
