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

import com.davils.kapi.runtime.core.codec.fixture.Entry
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.problem.Problem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.Json

private const val WRITTEN: String = """{"id":"1","deletedAt":null}"""

private const val MISSING: String = """{"id":"1"}"""

private val entry: Entry = Entry(id = "1", removal = null)

private val strict: Codecs = codecs { json = Json { ignoreUnknownKeys = true } }

private fun Codecs.entry(text: String): Decoding<Entry> =
    decode(Entry.serializer(), text.encodeToByteString(), "application/json")

class RequiredNullTest : FunSpec({
    test("a required member is written as null and an optional one is left out") {
        listOf(Codecs.Default, strict).forEach { codecs ->
            val json = codecs.codecFor(MediaType.Json).shouldNotBeNull()
            json.encode(Entry.serializer(), entry).decodeToString() shouldBe WRITTEN
        }
    }

    test("CBOR carries the same members as JSON") {
        val cbor = Codecs.Default.codecFor("application/cbor").shouldNotBeNull()
        val content = cbor.encode(Entry.serializer(), entry)

        strict.decode(Entry.serializer(), content, "application/cbor") shouldBe Decoding.Decoded(entry)
    }

    test("a missing required member counts as null for a peer before 2.1, and is refused by the strict JSON") {
        Codecs.Default.entry(MISSING) shouldBe Decoding.Decoded(entry)
        Codecs.Default.entry(WRITTEN) shouldBe Decoding.Decoded(entry)
        strict.entry(WRITTEN) shouldBe Decoding.Decoded(entry)
        val refused = strict.entry(MISSING).shouldBeInstanceOf<Decoding.Failed>()
        refused.reason shouldContain "deletedAt"
    }

    test("a JSON of the application that leaves out nulls keeps doing so") {
        val quiet = codecs { json = Json { explicitNulls = false } }
        val json = quiet.codecFor(MediaType.Json).shouldNotBeNull()

        json.encode(Entry.serializer(), entry).decodeToString() shouldBe MISSING
        quiet.entry(MISSING) shouldBe Decoding.Decoded(entry)
    }

    test("a form leaves out what is null, since it cannot carry it") {
        val form = Codecs.Default.codecFor("application/x-www-form-urlencoded").shouldNotBeNull()
        val content = form.encode(Entry.serializer(), entry)

        content.decodeToString() shouldBe "id=1"
        form.decode(Entry.serializer(), content) shouldBe Decoding.Decoded(entry)
    }

    test("a problem written as a body leaves out what has its default") {
        val json = Codecs.Default.codecFor(MediaType.ProblemJson).shouldNotBeNull()

        json.encode(Problem.serializer(), Problem(status = 404)).decodeToString() shouldBe """{"status":404}"""
    }
})
