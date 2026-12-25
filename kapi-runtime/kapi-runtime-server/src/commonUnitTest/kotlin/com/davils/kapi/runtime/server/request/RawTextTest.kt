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

import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.fixture.probe
import com.davils.kapi.runtime.server.fixture.statusLineOf
import com.davils.kapi.runtime.server.operation
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlin.time.Duration.Companion.seconds

private const val TEXT: String = "ok😀ü"

private val strings: ParameterType<String> = ParameterType(String.serializer(), isQuoted = true)

private val format: ParameterFormat = ParameterFormat(name = "q", style = ParameterStyle.Form, isExploded = true)

private val fields: KSerializer<Map<String, String>> = MapSerializer(String.serializer(), String.serializer())

private fun request(): String {
    val body = "q=$TEXT"
    val length = body.encodeToByteArray().size
    val head = listOf(
        "POST $PROBE?q=$TEXT HTTP/1.1",
        "Host: localhost",
        "Connection: close",
        "Cookie: q=$TEXT",
        "Content-Type: application/x-www-form-urlencoded",
        "Content-Length: $length",
    )
    return head.joinToString("") { line -> "$line\r\n" } + "\r\n$body"
}

class RawTextTest : FunSpec({
    test("text that was sent without percent-encoding stays as it is").config(timeout = 20.seconds) {
        val seen = mutableListOf<String?>()
        val operation = probe { input ->
            listOf(Place.Query, Place.Cookie).forEach { place ->
                seen += input.value(place = place, format = format, type = strings, isRequired = false)
            }
            seen += input.body(deserializer = fields, isRequired = true)?.get("q")
        }

        onCio(routes = { operation(operation) }) { port -> statusLineOf(port, request()) shouldContain "200" }

        seen shouldBe listOf(TEXT, TEXT, TEXT)
    }
})
