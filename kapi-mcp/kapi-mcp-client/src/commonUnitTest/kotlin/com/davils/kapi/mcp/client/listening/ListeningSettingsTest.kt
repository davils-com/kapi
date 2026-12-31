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

package com.davils.kapi.mcp.client.listening

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

private fun configured(configure: ListeningSettingsBuilder.() -> Unit): ListeningSettingsBuilder.() -> Unit = configure

class ListeningSettingsTest : FunSpec({
    test("a connection listens by default") {
        val settings = ListeningSettingsBuilder().build()
        settings.toString() shouldBe "ListeningSettings(isEnabled=true, maxResources=256, maxAge=1h)"
    }

    test("the settings keep their bounds") {
        val table = mapOf(
            configured { maxResources = -1 } to "maxResources",
            configured { settle = 2.minutes } to "settle",
            configured { settle = -(1.minutes) } to "settle",
            configured { minPause = Duration.ZERO } to "minPause",
            configured { minPause = 2.minutes } to "maxPause",
            configured { maxAge = Duration.ZERO } to "maxAge",
            configured { maxAge = ListeningSettings.MAX_AGE + 1.days } to "maxAge",
        )
        table.forEach { [configure, problem] ->
            val builder = ListeningSettingsBuilder()
            builder.configure()
            shouldThrow<ValidationException> { builder.build() }.message shouldContain problem
        }
    }
})
