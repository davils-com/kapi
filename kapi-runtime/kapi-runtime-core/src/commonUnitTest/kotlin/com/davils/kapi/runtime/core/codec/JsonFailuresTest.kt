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

package com.davils.kapi.runtime.core.codec

import com.davils.kapi.runtime.core.codec.fixture.Pet
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

private const val SECRET: String = "SYNTHETIC-SECRET"

private const val UNREADABLE: String = "The content cannot be read as what was expected"

private const val NO_INTEGER: String = "The content holds no integer in the range of its type where it needs one"

private val limits: KSerializer<Map<String, Int>> = MapSerializer(String.serializer(), Int.serializer())

private fun reasonOf(content: String, deserializer: DeserializationStrategy<*> = Pet.serializer()): String {
    val decoding = Codecs.Default.decode(deserializer, content.encodeToByteString(), MediaType.Json)
    return decoding.shouldBeInstanceOf<Decoding.Failed>().reason
}

class JsonFailuresTest : FunSpec({
    context("the reason why JSON was not read") {
        test("names the place and never quotes the content") {
            reasonOf("""{"token":"$SECRET","name":{}}""") shouldBe "$UNREADABLE at path $.name"
            reasonOf("""{"name":"a","tag":["$SECRET"]}""") shouldNotContain SECRET
            reasonOf("""{"name":"a" $SECRET""") shouldNotContain SECRET
            reasonOf("""{"a":"$SECRET"}""", limits) shouldNotContain SECRET
            reasonOf("""{"a":"$SECRET"}""", limits) shouldBe "$NO_INTEGER at path $.a"
        }

        test("names the fields that are missing") {
            reasonOf("""{"token":"$SECRET"}""") shouldBe "The content lacks name"
        }

        test("shows the path on one line") {
            reasonOf("""{"a\u001b":"$SECRET"}""", limits) shouldBe """$NO_INTEGER at path $['a\u{001B}']"""

            val failure = SerializationException("Unexpected at path: $['a\u001b']\nJSON input: $SECRET")

            JsonFailures.reasonOf(failure) shouldEndWith """ at path $['a\u{001B}']"""
        }

        test("is general for a failure without a message") {
            JsonFailures.reasonOf(SerializationException()) shouldBe UNREADABLE
            JsonFailures.reasonOf(IllegalStateException(SECRET)) shouldBe UNREADABLE
        }
    }
})
