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

package com.davils.kapi.mcp.client.question

import com.davils.kapi.mcp.core.content.Content
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

private const val FOLDER: String = "file:///a"

private fun settingsOf(configure: AnswerSettingsBuilder.() -> Unit): AnswerSettings {
    val builder = AnswerSettingsBuilder()
    builder.configure()
    return builder.build()
}

private fun configured(configure: AnswerSettingsBuilder.() -> Unit): AnswerSettingsBuilder.() -> Unit = configure

class AnswerSettingsTest : FunSpec({
    test("nobody answers by default") {
        val settings = settingsOf { }
        val answering = listOf(settings.forms, settings.links, settings.sampling, settings.roots)
        answering.filterNotNull() shouldBe emptyList()
        settings.toString() shouldBe "AnswerSettings(isPassingOn=false, maxRounds=8, maxOpen=16, timeout=5m)"
    }

    test("the settings keep their bounds") {
        val table = mapOf(
            configured { maxRounds = -1 } to "maxRounds",
            configured { maxRounds = AnswerSettings.MAX_ROUNDS + 1 } to "maxRounds",
            configured { maxOpen = 0 } to "maxOpen",
            configured { timeout = Duration.ZERO } to "timeout",
            configured { timeout = 2.days } to "timeout",
        )
        table.forEach { [configure, problem] ->
            val failure = shouldThrow<ValidationException> { settingsOf(configure) }
            failure.message shouldContain problem
        }
    }

    test("a root is a folder") {
        val root = Root(uri = FOLDER, name = "A")
        root shouldBe Root(uri = FOLDER, name = "A")
        root.hashCode() shouldBe Root(uri = FOLDER, name = "A").hashCode()
        listOf(Root(FOLDER), Root(uri = "file:///b", name = "A"), "a").forEach { other -> root shouldNotBe other }
        root.toString() shouldBe """Root("$FOLDER")"""
        shouldThrow<IllegalArgumentException> { Root("https://example.com") }
    }

    test("what a model said shows its name only") {
        SamplingResult(content = Content.Text("secret"), model = "m").toString() shouldBe """SamplingResult("m")"""
    }
})
