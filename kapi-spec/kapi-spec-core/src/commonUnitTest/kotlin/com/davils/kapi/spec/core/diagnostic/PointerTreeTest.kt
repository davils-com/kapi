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

package com.davils.kapi.spec.core.diagnostic

import com.davils.kaml.core.Yaml
import com.davils.kaml.core.YamlParseResult
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs

private const val PATHS: String = "paths"

private const val PETS: String = "/pets"

private val reported: JsonPointer = JsonPointer.of(PATHS, PETS, "get")

private fun YamlParseResult.root(): YamlNode {
    val parsed = shouldBeInstanceOf<YamlParseResult.Parsed>()
    val document = parsed.stream.single.shouldNotBeNull()
    return document.root
}

class PointerTreeTest : FunSpec({
    context("a pointer tree") {
        test("relates a place to a reported place, its ancestors, its siblings and its descendants") {
            val tree = PointerTree(listOf(reported))

            tree.isRelated(reported) shouldBe true
            tree.isRelated(JsonPointer.of(PATHS, PETS)) shouldBe true
            tree.isRelated(JsonPointer.of(PATHS, PETS, "put")) shouldBe true
            tree.isRelated(JsonPointer.of(PATHS, PETS, "get", "responses")) shouldBe true
            tree.isRelated(JsonPointer.of(PATHS, "/users", "get")) shouldBe false
            tree.isRelated(JsonPointer.of("info")) shouldBe false
        }

        test("knows whether it holds a place below another") {
            val tree = PointerTree(listOf(reported))

            tree.hasBelow(JsonPointer.of(PATHS)) shouldBe true
            tree.hasBelow(reported) shouldBe false
            tree.hasBelow(JsonPointer.of("info")) shouldBe false
        }

        test("relates a place below a reported place and answers for the root") {
            val tree = PointerTree(listOf(JsonPointer.of(PATHS), JsonPointer.ROOT))

            tree.isRelated(JsonPointer.of(PATHS, PETS, "get")) shouldBe true
            tree.hasBelow(JsonPointer.of("info", "title")) shouldBe false
        }

        test("knows whether a place itself was reported") {
            val tree = PointerTree(listOf(reported))

            tree.isReported(reported) shouldBe true
            tree.isReported(JsonPointer.of(PATHS, PETS)) shouldBe false
            tree.isReported(JsonPointer.of(PATHS, PETS, "get", "tags")) shouldBe false
        }

        test("leaves its places out of a document") {
            val node = Yaml.Default.parse("{a: {b: 1, c: 2}, d: [{e: 1, f: 2}, 3], ? [g] : 1}").root()
            val places = listOf(JsonPointer.of("a", "b"), JsonPointer.of("d", "0", "f"), JsonPointer.of("x"))

            PointerTree(places).changed(node) { null } shouldBe
                Yaml.Default.parse("{a: {c: 2}, d: [{e: 1}, 3], ? [g] : 1}").root()
            PointerTree(emptyList()).changed(node) { null } shouldBeSameInstanceAs node
        }

        test("keeps the count of the items and the text of a value it leads below") {
            val node = Yaml.Default.parse("{a: 1, d: [2, 3]}").root()
            val places = listOf(JsonPointer.of("a", "b"), JsonPointer.of("d", "0"))

            PointerTree(places).changed(node) { null } shouldBe node
        }

        test("relates nothing when nothing was reported") {
            val tree = PointerTree(emptyList())

            tree.isRelated(JsonPointer.ROOT) shouldBe false
            tree.hasBelow(JsonPointer.ROOT) shouldBe false
        }
    }
})
