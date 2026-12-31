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

package com.davils.kapi.mcp.client.process

import com.davils.kapi.mcp.client.process.fixture.Heard
import com.davils.kapi.mcp.client.process.fixture.launcherOf
import com.davils.kapi.mcp.client.process.fixture.lined
import com.davils.knot.process.ProcessStream
import com.davils.knot.testing.ScriptedConversation
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val SHORT: Int = 8

private const val FLOOD: Int = 100

private const val LINES: Int = 3

private suspend fun ScriptedConversation.complain(text: String) {
    write(text.encodeToByteString(), ProcessStream.Error)
}

private suspend fun logged(
    configure: ProcessLineSettingsBuilder.() -> Unit = {},
    behaviour: suspend ScriptedConversation.(Heard) -> Unit,
): List<ProgramLogEntry> {
    val entries = mutableListOf<ProgramLogEntry>()
    val heard = Heard()
    val launcher = launcherOf {
        behaviour(heard)
        0
    }
    val all: ProcessLineSettingsBuilder.() -> Unit = {
        log = ProgramLog(entries::add)
        configure()
    }
    lined(launcher, configure = all) { line ->
        line.open(heard).shouldBeNull()
        heard.end() shouldBe 1
    }
    return entries
}

class LogTest : FunSpec({
    test("what a program writes to its standard error reaches the log, line by line and harmless") {
        val entries = logged {
            complain("star")
            complain("ted\r\n\u001b[31mred\n")
            complain("last")
        }
        entries.map(ProgramLogEntry::text).first() shouldBe "started"
        entries.map(ProgramLogEntry::text).last() shouldBe "last"
        entries.map(ProgramLogEntry::text)[1] shouldNotContain "\u001b"
        entries.map(ProgramLogEntry::skipped).toSet() shouldBe setOf(0L)
        entries.first().toString() shouldNotContain "started"
    }

    test("a long line is shortened") {
        val entries = logged({ maxLogLength = SHORT }) {
            complain("x".repeat(FLOOD))
            complain("x".repeat(FLOOD) + "\nnext\n")
            complain("y".repeat(FLOOD) + "\n")
        }

        entries.size shouldBe LINES
        entries.first().text shouldStartWith "x".repeat(SHORT) + "…"
        entries[1].text shouldBe "next"
        entries.last().text shouldStartWith "y".repeat(SHORT) + "…"
    }

    test("a flood is thinned out and counted") {
        val time = TestTimeSource()
        val limits: ProcessLineSettingsBuilder.() -> Unit = {
            maxLogLines = 2
            timeSource = time
        }
        val entries = logged(limits) { heard ->
            complain("x\n".repeat(FLOOD))
            write("{}\n".encodeToByteString())
            heard.messages(1) shouldBe listOf("{}")
            time += 1.seconds
            complain("later\n")
        }
        entries.size shouldBe LINES
        entries.last().text shouldBe "later"
        entries.last().skipped shouldBe (FLOOD - 2).toLong()
    }

    test("a log that fails or is not there holds nothing back") {
        logged({ log = ProgramLog { error("full") } }) { complain("one\ntwo\n") } shouldBe emptyList()
        logged({ log = null }) { complain("one\ntwo") } shouldBe emptyList()
        ProgramLogEntry(text = "one", skipped = 1).toString() shouldContain "skipped=1"
    }
})
