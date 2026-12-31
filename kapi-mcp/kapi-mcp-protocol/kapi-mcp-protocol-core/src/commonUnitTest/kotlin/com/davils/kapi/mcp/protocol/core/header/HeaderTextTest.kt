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

package com.davils.kapi.mcp.protocol.core.header

import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class HeaderTextTest : FunSpec({
    test("plain text stays as it is") {
        listOf("", "a", "a b", "~!", "note://day/monday", "=?base64?x").forEach { text ->
            HeaderText.encode(text) shouldBe text
            HeaderText.decodeOrNull(text) shouldBe text
        }
    }

    test("everything else is written in Base64 and reads back") {
        listOf(" a", "a ", "ä", "a\nb", "\u0000", "\u007f", "=?base64?YQ==?=", "=?base64??=").forEach { text ->
            val value = HeaderText.encode(text)
            value.all { char -> char in ' '..'~' } shouldBe true
            value.startsWith("=?base64?") shouldBe true
            HeaderText.decodeOrNull(value) shouldBe text
        }
    }

    test("broken Base64 and broken UTF-8 are no text") {
        HeaderText.decodeOrNull("=?base64?!?=") shouldBe null
        HeaderText.decodeOrNull("=?base64?ww==?=") shouldBe null
    }
})
