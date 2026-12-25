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

package com.davils.kapi.runtime.core.wire

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.fixture.Marked
import com.davils.kapi.runtime.core.fixture.MarkedNote
import com.davils.kapi.runtime.core.fixture.MarkedSerializer
import com.davils.kapi.runtime.core.negotiation.MediaType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val REFUSED: String = "The content holds null where it needs a value or nothing at path $"

private const val SIZE_REFUSED: String = "$REFUSED.size"

private const val NULL_SIZE: String = """{"id":"1","size":null}"""

private val note: MarkedNote = MarkedNote(id = "1", size = 5, kind = null)

private fun <T> read(serializer: KSerializer<T>, text: String): Decoding<T> =
    Codecs.Default.decode(serializer, text.encodeToByteString(), "application/json")

class NeverNullTest : FunSpec({
    test("null for a marked property is refused with its path, and a missing one is not") {
        read(MarkedNote.serializer(), NULL_SIZE) shouldBe Decoding.Failed(SIZE_REFUSED)
        read(MarkedNote.serializer(), """{"id":"1"}""") shouldBe Decoding.Decoded(MarkedNote(id = "1"))
        read(MarkedNote.serializer(), """{"id":"1","kind":null}""") shouldBe Decoding.Decoded(MarkedNote(id = "1"))
    }

    test("the mark holds in lists and maps, and a null under the same name elsewhere is no matter") {
        val notes = ListSerializer(MarkedNote.serializer())
        val sizes = MapSerializer(String.serializer(), MarkedNote.serializer())

        read(notes, """[{"id":"1"},$NULL_SIZE]""") shouldBe Decoding.Failed("$REFUSED[1].size")
        read(sizes, """{"size":$NULL_SIZE}""") shouldBe Decoding.Failed("$REFUSED.size.size")
        read(MarkedNote.serializer(), """{"id":"1","other":{"size":null}}""") shouldBe
            Decoding.Decoded(MarkedNote(id = "1"))
    }

    test("CBOR refuses it too") {
        val cbor = Codecs.Default.codecFor("application/cbor").shouldNotBeNull()
        val element = JsonObject(mapOf("id" to JsonPrimitive("1"), "size" to JsonNull))
        val content = cbor.encode(JsonObject.serializer(), element)

        cbor.decode(MarkedNote.serializer(), content) shouldBe Decoding.Failed(SIZE_REFUSED)
    }

    test("a choice reads its members as strictly as any other content and says why it refuses one") {
        read(MarkedSerializer, """{"id":"1","size":5}""") shouldBe Decoding.Decoded(note)
        read(MarkedSerializer, NULL_SIZE) shouldBe Decoding.Failed(SIZE_REFUSED)
        read(MarkedSerializer, """{"id":"1","size":"5"}""") shouldBe
            Decoding.Failed("The content holds no integer in the range of its type where it needs one at path $.size")
        read(MarkedSerializer, "{}") shouldBe Decoding.Failed("The content cannot be read as what was expected")
    }

    test("a choice is written as the object it is") {
        val json = Codecs.Default.codecFor(MediaType.Json).shouldNotBeNull()

        json.encode(ListSerializer(MarkedSerializer), listOf<Marked>(note)).decodeToString() shouldBe
            """[{"id":"1","size":5}]"""
    }
})
