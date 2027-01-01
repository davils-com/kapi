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

import com.davils.kapi.mcp.core.call.LogEntry
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.failureOrNull
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class LogJsonTest : FunSpec({
    test("every level reads as it was written") {
        LogLevel.entries.forEach { level -> LogJson.levelIn(LogJson.asking(level)) shouldBe Outcome.Success(level) }
        LogJson.nameOf(LogLevel.Warning) shouldBe "warning"
    }

    test("a level the protocol does not have is none") {
        listOf("{}", """{"level":"loud"}""", """{"level":"Info"}""", """{"level":1}""").forEach { text ->
            LogJson.levelIn(objectOf(text)).failureOrNull()?.code shouldBe ErrorCodes.INVALID_PARAMS
        }
    }

    test("an entry reads as it was written") {
        val named = LogEntry(level = LogLevel.Error, data = objectOf("""{"a":1}"""), logger = "db")
        LogJson.write(named) shouldBe objectOf("""{"level":"error","logger":"db","data":{"a":1}}""")
        listOf(named, LogEntry(LogLevel.Debug, "a")).forEach { entry ->
            LogJson.entryOrNull(LogJson.write(entry)) shouldBe entry
        }
        listOf("{}", """{"level":"info"}""", """{"level":"loud","data":1}""").forEach { text ->
            LogJson.entryOrNull(objectOf(text)) shouldBe null
        }
    }
})
