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

import com.davils.kapi.mcp.core.ContributionLimits
import com.davils.kapi.mcp.core.content.Icon
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

private const val NAME: String = "notes"

private const val VERSION: String = "1.0"

private val icon: Icon = Icon("https://notes.example/icon.png")

private fun refused(name: String = NAME, version: String = VERSION, block: ServerProfileBuilder.() -> Unit = {}) {
    shouldThrow<ValidationException> { serverProfile(name = name, version = version, block = block) }
}

class ServerProfileTest : FunSpec({
    test("a profile needs a name and a version alone") {
        val profile = serverProfile(name = NAME, version = VERSION)
        profile.title shouldBe null
        profile.instructions shouldBe null
        profile.icons shouldBe emptyList()
        profile.hasContributedInstructions shouldBe true
        profile.timeToLive shouldBe Duration.ZERO
        profile.isShared shouldBe false
    }

    test("a profile keeps what it was told") {
        val profile = serverProfile(name = NAME, version = VERSION) {
            title = "Notes"
            instructions = "Be brief."
            hasContributedInstructions = false
            pageSize = 1
            timeToLive = 5.minutes
            isShared = true
            icon(icon)
        }
        profile.title shouldBe "Notes"
        profile.instructions shouldBe "Be brief."
        profile.hasContributedInstructions shouldBe false
        profile.pageSize shouldBe 1
        profile.timeToLive shouldBe 5.minutes
        profile.isShared shouldBe true
        profile.icons shouldBe listOf(icon)
        profile.toString() shouldBe """ServerProfile("notes", "1.0")"""
    }

    test("a profile has bounds") {
        refused(name = " ")
        refused(version = "")
        refused(name = "n".repeat(ContributionLimits.MAX_TITLE_LENGTH + 1))
        refused { title = "t".repeat(ContributionLimits.MAX_TITLE_LENGTH + 1) }
        refused { instructions = "i".repeat(ContributionLimits.MAX_DESCRIPTION_LENGTH + 1) }
        refused { repeat(ContributionLimits.MAX_ICONS + 1) { icon(icon) } }
        refused { pageSize = 0 }
        refused { timeToLive = (-1).milliseconds }
        refused { timeToLive = ServerProfile.MAX_TIME_TO_LIVE + 1.days }
    }
})
