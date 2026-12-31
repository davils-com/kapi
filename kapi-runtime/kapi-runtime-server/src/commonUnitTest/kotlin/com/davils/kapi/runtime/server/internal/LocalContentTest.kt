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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.server.local.LocalFailure
import com.davils.kapi.runtime.server.local.reply
import com.davils.kapi.runtime.server.local.text
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.builtins.serializer

private const val OK: Int = 200

private const val LENGTH: Int = 3

class LocalContentTest : FunSpec({
    test("a value is written by the codecs and counts with its length") {
        val content = LocalContent(Codecs.Default)
        val value = reply(OK) { json(String.serializer(), "a") }
        val collected = content.collected(value, LENGTH)
        collected.reply().text() shouldBe "\"a\""
        content.collected(value, LENGTH - 1) shouldBe Outcome.Failure(LocalFailure.TooLarge)
    }
})
