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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.destination.IpAddress
import com.davils.kapi.runtime.server.fixture.requestOf
import com.davils.kapi.runtime.server.request.Peer
import com.davils.kapi.runtime.server.request.Request
import com.davils.kontinuity.ratelimiter.rateLimiterConfig
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val MANY: Int = 200

private fun from(address: String): Request = requestOf(peer = Peer(IpAddress.parse(address)))

class FailedAttemptsTest : FunSpec({
    val config = rateLimiterConfig {
        limitForPeriod = 2
        limitRefreshPeriod = 1.minutes
    }

    test("an address waits once its attempts are used up and gets one back per share of the period") {
        val time = TestTimeSource()
        val attempts = FailedAttempts(config, time)
        val guessing = from("10.0.0.1")

        attempts.count(guessing)
        attempts.waitOf(guessing).shouldBeNull()
        attempts.count(guessing)
        attempts.waitOf(guessing) shouldBe 30.seconds
        attempts.waitOf(from("10.0.0.2")).shouldBeNull()
        time += 30.seconds
        attempts.waitOf(guessing).shouldBeNull()
        attempts.count(guessing)
        attempts.waitOf(guessing) shouldBe 30.seconds
    }

    test("attempts that failed at the same time beyond the limit are waited for too, for an hour at most") {
        val attempts = FailedAttempts(config, TestTimeSource())
        val guessing = from("10.0.0.1")

        repeat(times = 4) { attempts.count(guessing) }
        attempts.waitOf(guessing) shouldBe 90.seconds
        repeat(MANY) { attempts.count(guessing) }
        attempts.waitOf(guessing) shouldBe 1.hours
    }
})
