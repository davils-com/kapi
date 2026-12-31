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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val TEXT: String =
    """{"a":1.50,"b":[12345678901234567890.123456789,{"c":-0}],"d":1e3,"e":7,"f":"1.50","g":true,"h":null}"""

private val json: JsonObject = Json.parseToJsonElement(TEXT).jsonObject

private fun copied(value: JsonObject): String = Json.encodeToJsonElement(JsonObject.serializer(), value).toString()

class ExactNumbersTest : FunSpec({
    test("every number stays as it is written") {
        copied(ExactNumbers.of(json)) shouldBe TEXT
    }

    test("the marked object equals the other one") {
        ExactNumbers.of(json) shouldBe json
    }

    test("a literal that is no number is left alone") {
        val lenient = Json { isLenient = true }.parseToJsonElement("""{"a":NaN,"b":word}""").jsonObject

        ExactNumbers.of(lenient) shouldBe lenient
    }
})
