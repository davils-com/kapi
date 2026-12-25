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

package com.davils.kapi.runtime.yaml.internal

import com.davils.kaml.core.Yaml
import com.davils.kaml.core.YamlParseResult
import com.davils.kaml.core.limit.YamlLimits
import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.yamlMapping
import com.davils.kaml.core.node.yamlScalar
import com.davils.kaml.core.node.yamlSequence
import com.davils.kaml.serialization.json.toYamlNode
import com.davils.kapi.runtime.core.codec.JsonTrees
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.parseDecimalOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal class YamlWriter(private val yaml: Yaml, private val limits: YamlLimits) {
    private val maximumVisits: Long = limits.maximumNodes + limits.maximumAliasExpansion

    private var visits: Long = 0L

    private val writing = DeepRecursiveFunction<Pair<JsonElement, Int>, YamlNode> { [element, depth] ->
        write(element, depth)
    }

    fun node(element: JsonElement): YamlNode = writing(element to 0)

    private suspend fun DeepRecursiveScope<Pair<JsonElement, Int>, YamlNode>.write(
        element: JsonElement,
        depth: Int,
    ): YamlNode {
        visits += 1
        val isTooDeep = element !is JsonPrimitive && depth + 1 >= limits.maximumDepth
        if (visits > maximumVisits) refuse("The value holds more than $maximumVisits elements")
        if (isTooDeep) refuse("The value nests deeper than ${limits.maximumDepth} levels")
        return when (element) {
            is JsonPrimitive -> scalar(element)
            is JsonArray -> yamlSequence(element.map { item -> callRecursive(item to depth + 1) })
            is JsonObject -> yamlMapping(element.map { [name, item] -> entry(name, callRecursive(item to depth + 1)) })
        }
    }

    private fun entry(name: String, value: YamlNode): YamlEntry =
        YamlEntry(key = JsonPrimitive(name).toYamlNode(limits), value = value)

    private fun scalar(primitive: JsonPrimitive): YamlNode {
        val isNumber = !primitive.isString && JsonTrees.numberOrNull(primitive.content) != null
        if (!isNumber) return primitive.toYamlNode(limits)
        return number(primitive.content)
    }

    private fun number(content: String): YamlNode {
        val whole = content.toLongOrNull() ?: return fraction(content)
        return yamlScalar(whole)
    }

    private fun fraction(content: String): YamlNode {
        val double = parseDecimalOrNull(content)
        if (double == null || double.toString() != content) return exact(content)
        return yamlScalar(double)
    }

    private fun exact(content: String): YamlNode {
        val parsed = yaml.parse(content)
        if (parsed !is YamlParseResult.Parsed) refuse("The value holds a number that is too long for YAML")
        val document = parsed.stream.documents.single()
        return document.root
    }

    private fun refuse(reason: String): Nothing = throw SerializationException(reason)
}
