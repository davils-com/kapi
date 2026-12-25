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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith

private const val SHOWN: Int = 1_024

class ShownTextTest : FunSpec({
    test("a value is shown on one line that controls no terminal") {
        ShownText.of("a\nb\u001B[2J") shouldBe "a\\nb\\u{001B}[2J"
        ShownText.of(listOf("a\r", "b")) shouldBe "[a\\r, b]"
        ShownText.of(null) shouldBe "null"
    }

    test("text that was shown before is not escaped twice") {
        ShownText.of(ShownText.of("a\nb")) shouldBe "a\\nb"
    }

    test("a long value is shortened and says so") {
        ShownText.of("a".repeat(SHOWN)) shouldBe "a".repeat(SHOWN)
        ShownText.of("a".repeat(SHOWN + 2)) shouldEndWith "a…(+2 chars)"
    }
})
