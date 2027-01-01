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

package com.davils.kapi.mcp.core

import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.LogEntry
import com.davils.kapi.mcp.core.call.LogLevel
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.core.reply.InputKind
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

private fun hearing(level: LogLevel, heard: MutableList<LogEntry>): CallContext = callContext {
    askable = setOf(InputKind.Form)
    onLog(level) { entry -> heard += entry }
}

class CallLogTest : FunSpec({
    test("a call tells what the caller wants to hear") {
        val heard = mutableListOf<LogEntry>()
        val context = hearing(LogLevel.Notice, heard)
        context.log(LogLevel.Info, "quiet")
        context.log(LogLevel.Notice, "just")
        context.log(LogEntry(level = LogLevel.Emergency, data = JsonArray(emptyList()), logger = "a"))
        heard shouldBe listOf(
            LogEntry(LogLevel.Notice, "just"),
            LogEntry(level = LogLevel.Emergency, data = JsonArray(emptyList()), logger = "a"),
        )
    }

    test("a call nobody listens to says nothing") {
        CallContext.EMPTY.logLevel shouldBe null
        CallContext.EMPTY.log(LogLevel.Emergency, "a")
    }

    test("an entry that is too large is left out, and a listener that fails does not end the call") {
        val heard = mutableListOf<LogEntry>()
        val large = JsonArray(List(ContributionLimits.MAX_NODES) { JsonPrimitive(0) })
        hearing(LogLevel.Debug, heard).log(LogEntry(LogLevel.Error, large))
        heard shouldBe emptyList()
        callContext { onLog(LogLevel.Debug) { error("gone") } }.log(LogLevel.Error, "a")
    }

    test("a call within a call is heard as well, but asks on its own") {
        val heard = mutableListOf<LogEntry>()
        val inner = hearing(LogLevel.Info, heard).nested()
        inner.log(LogLevel.Info, "inner")
        heard shouldBe listOf(LogEntry(LogLevel.Info, "inner"))
        inner.askable shouldBe emptySet()
        inner.logLevel shouldBe LogLevel.Info
    }
})
