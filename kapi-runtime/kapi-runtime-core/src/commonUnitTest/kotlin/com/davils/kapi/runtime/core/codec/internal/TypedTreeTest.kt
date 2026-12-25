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

package com.davils.kapi.runtime.core.codec.internal

import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.codec.fixture.Folder
import com.davils.kapi.runtime.core.codec.fixture.Measures
import com.davils.kapi.runtime.core.fixture.MarkedSerializer
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private const val DEPTH: Int = 4

private const val FREE_DEPTH: Int = 8

private const val TOO_DEEP: String = "A typed value of the content nests deeper than 4 levels at path $"

private fun fitted(descriptor: SerialDescriptor, text: String): Decoding<JsonElement> {
    val dialect = JsonDialect(Json.configuration)
    val tree = TypedTree(maxFreeFormDepth = FREE_DEPTH, dialect = dialect, isText = false, maxDepth = DEPTH)
    return tree.fitted(descriptor, Json.parseToJsonElement(text))
}

class TypedTreeTest : FunSpec({
    test("a typed value nests as deep as the stack holds and not one level more") {
        val atLimit = """{"folders":[{"folders":[]}]}"""
        val beyond = """{"folders":[{"folders":[{}]}]}"""

        fitted(Folder.serializer().descriptor, atLimit) shouldBe Decoding.Decoded(Json.parseToJsonElement(atLimit))
        val refused = fitted(Folder.serializer().descriptor, beyond).shouldBeInstanceOf<Decoding.Failed>()

        refused.reason shouldBe "$TOO_DEEP.folders[0].folders[0]"
    }

    test("a free-form value nests deeper than a typed one") {
        val meta = """{"meta":[[[[[[1]]]]]]}"""

        fitted(Measures.serializer().descriptor, meta).shouldBeInstanceOf<Decoding.Decoded<*>>()
    }

    test("the choice of a union and a member nobody knows count like a typed value") {
        val deep = """{"id":"1","other":[[[[1]]]]}"""

        listOf(MarkedSerializer.descriptor, Folder.serializer().descriptor).forEach { descriptor ->
            val refused = fitted(descriptor, deep).shouldBeInstanceOf<Decoding.Failed>()

            refused.reason shouldStartWith "$TOO_DEEP.other"
        }
    }
})
