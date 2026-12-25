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
import com.davils.kaml.core.limit.YamlLimitsBuilder
import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.yamlMapping
import com.davils.kaml.core.node.yamlScalar
import com.davils.kaml.core.node.yamlSequence
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.yaml.yamlCodec
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private const val DEPTH: Int = 3

private const val NODES: Long = 2L

private const val EXPANSION: Long = 1L

private fun limits(configure: YamlLimitsBuilder.() -> Unit): YamlLimits = yamlCodec { limits(configure) }.limits

private fun nested(levels: Int): YamlNode =
    (1..levels).fold<Int, YamlNode>(yamlScalar(1L)) { inner, _ -> yamlSequence(listOf(inner)) }

private fun numbers(count: Int): YamlNode = yamlSequence(List(count) { index -> yamlScalar(index.toLong()) })

private fun read(node: YamlNode, limits: YamlLimits = YamlLimits.Untrusted): Decoding<JsonElement> =
    YamlReader(limits).element(node)

class YamlReaderTest : FunSpec({
    test("a tree at the limit of the depth is read and one level more is refused") {
        val shallow = limits { maximumDepth = DEPTH }

        read(nested(DEPTH - 1), shallow) shouldBe Decoding.Decoded(Json.parseToJsonElement("[[1]]"))
        read(nested(DEPTH), shallow) shouldBe Decoding.Failed("The document nests deeper than $DEPTH levels")
    }

    test("a tree with as many nodes as its limits allow is read and one node more is refused") {
        val few = limits {
            maximumNodes = NODES
            maximumAliasExpansion = EXPANSION
        }

        read(numbers(count = 2), few) shouldBe Decoding.Decoded(Json.parseToJsonElement("[0, 1]"))
        read(numbers(count = 3), few) shouldBe Decoding.Failed("The document expands to more than 3 nodes")
    }

    test("the first failure is the one that is named") {
        val entries = listOf(1L, 2L).map { key -> YamlEntry(key = yamlScalar(key), value = yamlScalar("a")) }

        read(yamlMapping(entries)) shouldBe Decoding.Failed("A key of the document is no string")
    }
})
