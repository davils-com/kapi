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

package com.davils.kapi.mcp.client.internal.listening

import com.davils.kapi.mcp.client.listening.ListeningSettingsBuilder
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class PausesTest : FunSpec({
    test("every pause is up to twice as long as the one before, until a subscription lasted") {
        val builder = ListeningSettingsBuilder()
        builder.maxPause = 4.seconds
        val pauses = Pauses(builder.build())
        val longest = listOf(1.seconds, 2.seconds, 4.seconds, 4.seconds)
        longest.forEach { limit -> (pauses.after(Duration.ZERO) in limit / 2..limit) shouldBe true }
        (pauses.after(1.minutes) in 1.seconds / 2..1.seconds) shouldBe true
    }
})
