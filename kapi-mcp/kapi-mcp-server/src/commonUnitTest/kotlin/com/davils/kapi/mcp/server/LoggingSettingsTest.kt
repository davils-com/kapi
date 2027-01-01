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

import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private fun settingsOf(block: LoggingSettingsBuilder.() -> Unit = {}): LoggingSettings =
    serverProfile(name = "notes", version = "1") { logging(block) }.logging

class LoggingSettingsTest : FunSpec({
    test("a server tells nothing unless it is told to") {
        serverProfile(name = "notes", version = "1").logging.isEnabled shouldBe false
        settingsOf().toString() shouldBe "LoggingSettings(isEnabled=true, level=none, maxEntries=1000)"
    }

    test("a server keeps what it was told") {
        val settings = settingsOf {
            level = LogLevel.Warning
            maxEntries = 1
        }
        settings.toString() shouldBe "LoggingSettings(isEnabled=true, level=Warning, maxEntries=1)"
        settingsOf { isEnabled = false }.isEnabled shouldBe false
    }

    test("a request tells a bounded number of entries") {
        listOf(0, LoggingSettings.MAX_ENTRIES + 1).forEach { count ->
            shouldThrow<ValidationException> { settingsOf { maxEntries = count } }.message shouldContain "maxEntries"
        }
    }
})
