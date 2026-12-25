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

import com.davils.kaml.core.limit.YamlLimits
import com.davils.kaml.core.model.YamlTag
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.boolean
import com.davils.kaml.core.node.double
import com.davils.kaml.core.node.long
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.codec.JsonTrees
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

internal class YamlReader(limits: YamlLimits) {
    private val maximumDepth: Int = limits.maximumDepth

    private val maximumVisits: Long = limits.maximumNodes + limits.maximumAliasExpansion

    private var visits: Long = 0L

    private var failure: String? = null

    private val readers: Map<YamlTag, (YamlNode.Scalar) -> JsonElement?> = mapOf(
        YamlTag.NULL to { _ -> JsonNull },
        YamlTag.BOOLEAN to ::flag,
        YamlTag.INTEGER to ::integer,
        YamlTag.FLOAT to ::real,
    )

    private val reading = DeepRecursiveFunction<YamlNode, JsonElement> { node -> read(node) }

    fun element(root: YamlNode): Decoding<JsonElement> {
        if (root.depth >= maximumDepth) return Decoding.Failed("The document nests deeper than $maximumDepth levels")
        val element = reading(root)
        return failure?.let { reason -> Decoding.Failed(reason) } ?: Decoding.Decoded(element)
    }

    private suspend fun DeepRecursiveScope<YamlNode, JsonElement>.read(node: YamlNode): JsonElement {
        visits += 1
        if (visits > maximumVisits) fail("The document expands to more than $maximumVisits nodes")
        if (failure != null) return JsonNull
        return when (node) {
            is YamlNode.Scalar -> scalar(node)
            is YamlNode.Sequence -> JsonArray(node.items.map { item -> callRecursive(item) })
            is YamlNode.Mapping -> members(node)
        }
    }

    private suspend fun DeepRecursiveScope<YamlNode, JsonElement>.members(node: YamlNode.Mapping): JsonElement {
        val members = node.entries.map { entry -> nameOf(entry.key) to callRecursive(entry.value) }
        return JsonTrees.objectOrNull(members) ?: failed("A mapping of the document repeats a key")
    }

    private fun nameOf(key: YamlNode): String {
        val name = (key as? YamlNode.Scalar)?.takeIf { scalar -> scalar.tag == YamlTag.STRING }
        if (name == null) fail("A key of the document is no string")
        return name?.value.orEmpty()
    }

    private fun scalar(node: YamlNode.Scalar): JsonElement {
        val read = readers[node.tag] ?: return JsonPrimitive(node.value)
        return read(node) ?: failed("A number or a flag of the document is none JSON can hold")
    }

    private fun integer(node: YamlNode.Scalar): JsonElement? =
        JsonTrees.numberOrNull(node.value) ?: node.long()?.let(::JsonPrimitive)

    private fun real(node: YamlNode.Scalar): JsonElement? =
        JsonTrees.numberOrNull(node.value) ?: node.double()?.let(::JsonPrimitive)

    private fun flag(node: YamlNode.Scalar): JsonElement? = node.boolean()?.let(::JsonPrimitive)

    private fun failed(reason: String): JsonElement {
        fail(reason)
        return JsonNull
    }

    private fun fail(reason: String) {
        failure = failure ?: reason
    }
}
