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

package com.davils.kapi.runtime.server.request

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.probe
import com.davils.kapi.runtime.server.fixture.probing
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.reply
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement

private const val BAD_REQUEST: Int = 400

private const val DEEP: Int = 56

private const val LIMIT: String = "limit"

private val accepted: List<String> = listOf(
    """{"a":1}""",
    "12345678901234567890123",
    "[".repeat(DEEP) + "]".repeat(DEEP),
)

private val refused: List<String> = listOf(
    "1e999",
    "NaN",
    "Infinity",
    "abc",
    "0123",
    "[".repeat(DEEP + 1) + "]".repeat(DEEP + 1),
)

private val integers: List<String> = listOf("007", "%2B7", "%227%22", "0x7", "7f", "18446744073709551617", "%5B7%5D")

private val flags: List<String> = listOf("TRUE", "True", "%22true%22", "1")

private val list: KSerializer<List<JsonElement>> = ListSerializer(JsonElement.serializer())

private fun notes(stored: MutableList<JsonElement>): List<Operation> = listOf(
    Operation(name = "addNote", method = "POST", path = PROBE) { request ->
        val input = request.input()
        val note = input.body(JsonElement.serializer(), isRequired = true, mediaTypes = listOf(MediaRange.Json))
        note?.let(stored::add)
        input.refused().takeUnless { input.isValid } ?: reply(OK) { text("added") }
    },
    Operation(name = "listNotes", method = "GET", path = PROBE) {
        reply(OK) { json(list, stored) }
    },
)

private fun <T : Any> limit(deserializer: DeserializationStrategy<T>): Operation = probe(method = "GET") { input ->
    input.value(
        place = Place.Query,
        format = ParameterFormat(name = LIMIT, style = ParameterStyle.Form, isExploded = true),
        type = ParameterType(deserializer, isQuoted = false),
        isRequired = true,
    )
}

class FreeFormTest : FunSpec({
    test("a free-form value the server accepts is served and read again, and any other is refused") {
        val stored = mutableListOf<JsonElement>()

        serve(routes = { notes(stored).forEach { operation -> operation(operation) } }) {
            val statuses = (accepted + refused).map { note ->
                val response = client.post(PROBE) {
                    header(key = "Content-Type", value = "application/json")
                    setBody(note)
                }
                response.status.value
            }
            val listed = client.get(PROBE)
            val text = listed.bodyAsText()
            val read = Codecs.Default.decode(list, text.encodeToByteString(), "application/json")

            statuses shouldBe accepted.map { OK } + refused.map { BAD_REQUEST }
            listed.status.value shouldBe OK
            text shouldBe accepted.joinToString(separator = ",", prefix = "[", postfix = "]")
            read.shouldBeInstanceOf<Decoding.Decoded<List<JsonElement>>>()
        }
    }

    test("a parameter is a number or a flag only as RFC 8259 writes one") {
        probing(limit(Long.serializer())) {
            integers.map { text -> client.get("$PROBE?$LIMIT=$text").status.value } shouldBe
                integers.map { BAD_REQUEST }
            client.get("$PROBE?$LIMIT=-7").bodyAsText() shouldBe "-7"
        }
        probing(limit(Boolean.serializer())) {
            flags.map { text -> client.get("$PROBE?$LIMIT=$text").status.value } shouldBe flags.map { BAD_REQUEST }
            client.get("$PROBE?$LIMIT=true").bodyAsText() shouldBe "true"
        }
    }
})
