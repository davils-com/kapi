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

package com.davils.kapi.runtime.core.codec

import com.davils.kapi.runtime.core.codec.fixture.Folder
import com.davils.kapi.runtime.core.codec.fixture.Measures
import com.davils.kapi.runtime.core.codec.internal.fixture.collidingNames
import com.davils.kapi.runtime.core.codec.internal.fixture.onWorker
import com.davils.kapi.runtime.core.codec.internal.typedDepth
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val DEFAULT_NODES: Int = 250_000

private const val DEFAULT_MEMBERS: Int = 10_000

private const val JSON: String = "application/json"

private const val CBOR: String = "application/cbor"

private const val COLLIDING: Int = 5_000

private const val FREE_DEPTH: Int = 56

private val limited: Codecs = codecs {
    maxNodes = 4
    maxMembers = 2
}

private val tooMany: Decoding<Nothing> = Decoding.Failed("The content holds more than 4 values")

private val tooWide: Decoding<Nothing> = Decoding.Failed("An object of the content has more than 2 members")

private fun Codecs.json(text: String): Decoding<JsonElement> =
    decode(JsonElement.serializer(), text.encodeToByteString(), JSON)

private fun Codecs.cbor(hex: String): Decoding<JsonElement> =
    decode(JsonElement.serializer(), ByteString(hex.hexToByteArray()), CBOR)

class JsonLimitsTest : FunSpec({
    test("JSON and CBOR hold as many values as allowed and not one more") {
        limited.json("[1,2,3]").shouldBeInstanceOf<Decoding.Decoded<*>>()
        limited.cbor("83010203").shouldBeInstanceOf<Decoding.Decoded<*>>()

        limited.json("[1,2,3,4]") shouldBe tooMany
        limited.cbor("8401020304") shouldBe tooMany
        limited.json("[1,2,3,4,") shouldBe tooMany
    }

    test("an object has as many members as allowed and not one more") {
        limited.json("""{"a":1,"b":2}""").shouldBeInstanceOf<Decoding.Decoded<*>>()
        limited.cbor("a2616101616202").shouldBeInstanceOf<Decoding.Decoded<*>>()

        limited.json("""{"a":1,"b":2,"c":3}""") shouldBe tooWide
        limited.cbor("a3616101616202616303") shouldBe tooWide
    }

    test("the limits have defaults and hard ceilings") {
        Codecs.Default.maxNodes shouldBe DEFAULT_NODES
        Codecs.Default.maxMembers shouldBe DEFAULT_MEMBERS
        codecs { maxNodes = Codecs.HARD_NODES }.maxNodes shouldBe Codecs.HARD_NODES
        codecs { maxMembers = Codecs.HARD_MEMBERS }.maxMembers shouldBe Codecs.HARD_MEMBERS
        shouldThrow<ValidationException> { codecs { maxNodes = Codecs.HARD_NODES + 1 } }
        shouldThrow<ValidationException> { codecs { maxNodes = 0 } }
        shouldThrow<ValidationException> { codecs { maxMembers = Codecs.HARD_MEMBERS + 1 } }
        shouldThrow<ValidationException> { codecs { maxMembers = 0 } }
    }

    test("names that share a hash code are read into maps and free-form values in their order") {
        val names = collidingNames(COLLIDING)
        val members = names.joinToString(",") { name -> """"$name":1""" }

        val content = """{"sizes":{$members},"meta":{$members}}""".encodeToByteString()
        val decoded = Codecs.Default.decode(Measures.serializer(), content, JSON)

        val measures = decoded.shouldBeInstanceOf<Decoding.Decoded<Measures>>().value
        measures.sizes.keys.toList() shouldContainExactly names
        measures.meta
            .shouldBeInstanceOf<JsonObject>()
            .keys
            .toList() shouldContainExactly names
    }

    test("a free-form value nests as deep as it can be read again as a part of a list") {
        val deepest = "[".repeat(FREE_DEPTH) + "]".repeat(FREE_DEPTH)
        val codec = Codecs.Default
        val accepted = codec.json(deepest).shouldBeInstanceOf<Decoding.Decoded<JsonElement>>()
        val entry = JsonObject(mapOf("meta" to accepted.value))

        val list = JsonArray(listOf(JsonPrimitive(1), entry)).toString()

        codec.json(list.replace(oldValue = deepest, newValue = "1")).shouldBeInstanceOf<Decoding.Decoded<*>>()
        val refused = codec.json("[$deepest]").shouldBeInstanceOf<Decoding.Failed>()
        refused.reason shouldBe "A free-form value of the content nests deeper than 56 levels"
        val measures = codec.decode(Measures.serializer(), """{"meta":$deepest}""".encodeToByteString(), JSON)
        measures.shouldBeInstanceOf<Decoding.Decoded<*>>()
    }

    test("content at the hard depth is read within the stack of a worker thread") {
        val codecs = codecs { maxDepth = Codecs.HARD_DEPTH }
        val depth = Codecs.HARD_DEPTH * 7 / 8

        val decoded = onWorker { codecs.json("[".repeat(depth) + "]".repeat(depth)) }

        decoded.shouldBeInstanceOf<Decoding.Decoded<*>>()
    }

    test("a typed value nests as deep as the settings allow, up to what the stack holds, and not one level more") {
        val codecs = codecs { maxDepth = Codecs.HARD_DEPTH }
        val folders = typedDepth / 2
        val atLimit = """{"folders":[""".repeat(folders) + "]}".repeat(folders)
        val inner = """{"folders":[{}]}"""
        val beyond = atLimit.replace(oldValue = "[]", newValue = "[$inner]")

        val decoded = onWorker { codecs.decode(Folder.serializer(), atLimit.encodeToByteString(), JSON) }
        val refused = onWorker { codecs.decode(Folder.serializer(), beyond.encodeToByteString(), JSON) }

        decoded.shouldBeInstanceOf<Decoding.Decoded<*>>()
        refused.shouldBeInstanceOf<Decoding.Failed>()
    }
})
