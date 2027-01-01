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
import kotlin.time.Duration.Companion.milliseconds

private const val LISTENERS: Int = 1_000

private const val OWN_LISTENERS: Int = 32

private const val RESOURCES: Int = 100

private fun settingsOf(block: SubscriptionSettingsBuilder.() -> Unit = {}): SubscriptionSettings =
    serverProfile(name = "notes", version = "1") { subscriptions(block) }.subscriptions

class SubscriptionSettingsTest : FunSpec({
    test("a server tells of changes, to many clients and at most ten times a second") {
        val settings = settingsOf()
        settings.isEnabled shouldBe true
        settings.maxListeners shouldBe LISTENERS
        settings.maxListenersPerPrincipal shouldBe OWN_LISTENERS
        settings.maxResources shouldBe RESOURCES
        settings.interval shouldBe 100.milliseconds
        settings.maxListening shouldBe 1.hours
        settings.toString() shouldBe "SubscriptionSettings(isEnabled=true, maxListeners=1000, " +
            "maxListenersPerPrincipal=32, maxResources=100, interval=100ms, maxListening=1h)"
    }

    test("what is out of range is refused") {
        val wrong: Map<String, SubscriptionSettingsBuilder.() -> Unit> = mapOf(
            "maxListeners" to { maxListeners = 0 },
            "maxListenersPerPrincipal" to { maxListenersPerPrincipal = SubscriptionSettings.MAX_LISTENERS + 1 },
            "maxResources" to { maxResources = -1 },
            "must be at most" to { interval = 1.days },
            "interval" to { interval = (-1).days },
            "maxListening" to { maxListening = Duration.ZERO },
        )
        wrong.forEach { [text, block] ->
            shouldThrow<ValidationException> { settingsOf(block) }.message shouldContain text
        }
    }
})
