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
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

private fun settingsOf(block: ServerProfileBuilder.() -> Unit): TaskSettings =
    serverProfile(name = "notes", version = "1", block = block).tasks

class TaskSettingsTest : FunSpec({
    test("calls become tasks only where that is declared") {
        settingsOf {}.isEnabled shouldBe false
        settingsOf { tasks() }.isEnabled shouldBe true
        settingsOf { tasks { isEnabled = false } }.isEnabled shouldBe false
        settingsOf { tasks() }.toString() shouldBe "TaskSettings(isEnabled=true, after=10s, timeToLive=1h, " +
            "pollInterval=1s, maxTasks=1000, maxTasksPerPrincipal=32)"
    }

    test("what is out of range is refused") {
        val wrong: Map<String, TaskSettingsBuilder.() -> Unit> = mapOf(
            "after" to { after = (-1).hours },
            "tasks.after  must be at most" to { after = 2.hours },
            "timeToLive" to { timeToLive = Duration.ZERO },
            "tasks.timeToLive  must be at most" to { timeToLive = 31.days },
            "pollInterval" to { pollInterval = Duration.ZERO },
            "tasks.pollInterval  must be at most" to { pollInterval = 2.hours },
            "maxTasks" to { maxTasks = 0 },
            "maxTasksPerPrincipal" to { maxTasksPerPrincipal = TaskSettings.MAX_TASKS + 1 },
        )
        wrong.forEach { [text, block] ->
            shouldThrow<ValidationException> { settingsOf { tasks(block) } }.message shouldContain text
        }
    }
})
