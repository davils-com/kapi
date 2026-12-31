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

package com.davils.kapi.mcp.server

import com.davils.kore.core.validation.report.ValidationException
import com.davils.krypt.primitive.Crypto
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

private const val SHORT: Int = 16

private const val ROUNDS: Int = 8

private fun settingsOf(block: QuestionSettingsBuilder.() -> Unit = {}): QuestionSettings =
    serverProfile(name = "notes", version = "1") { questions(block) }.questions

class QuestionSettingsTest : FunSpec({
    test("a person has ten minutes and is asked up to eight times") {
        val settings = settingsOf()
        settings.timeout shouldBe 10.minutes
        settings.maxRounds shouldBe ROUNDS
        settings.keys shouldBe emptyList()
    }

    test("the settings show no key") {
        val key = Crypto().keys.generateSecret()
        settingsOf { keys = listOf(key) }.toString() shouldBe
            "QuestionSettings(keys=1, timeout=10m, maxRounds=8)"
    }

    test("what is out of range is refused") {
        val wrong: Map<String, QuestionSettingsBuilder.() -> Unit> = mapOf(
            "maxRounds" to { maxRounds = QuestionSettings.MAX_ROUNDS + 1 },
            "timeout" to { timeout = Duration.ZERO },
            "must be at most" to { timeout = 2.days },
            "must have 256 bits" to { keys = listOf(Crypto().keys.generateSecret(SHORT)) },
        )
        wrong.forEach { [text, block] ->
            shouldThrow<ValidationException> { settingsOf(block) }.message shouldContain text
        }
    }
})
