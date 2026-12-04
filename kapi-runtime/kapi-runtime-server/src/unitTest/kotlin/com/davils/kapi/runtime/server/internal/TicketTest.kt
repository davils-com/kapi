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

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val OK: Int = 200

private const val NO_CONTENT: Int = 204

private const val SERVER_ERROR: Int = 500

private val handlerTime: Duration = 5.milliseconds

class TicketTest : FunSpec({
    test("ends a permit exactly once, with the first of complete and release") {
        val completed = CountingPermit()
        val first = Ticket()
        first.hold(completed)
        first.handled(handlerTime)
        first.complete(OK)
        first.release()
        first.complete(SERVER_ERROR)

        completed.completions shouldBe listOf(handlerTime to OK)
        completed.releases shouldBe 0

        val released = CountingPermit()
        val second = Ticket()
        second.hold(released)
        second.release()
        second.complete(OK)

        released.releases shouldBe 1
        released.completions shouldBe emptyList()
    }

    test("does nothing without a permit and reports no negative handler time") {
        val empty = Ticket()
        empty.complete(OK)
        empty.release()

        val permit = CountingPermit()
        val ticket = Ticket()
        ticket.hold(permit)
        ticket.handled(-handlerTime)
        ticket.complete(NO_CONTENT)

        permit.completions shouldBe listOf(Duration.ZERO to NO_CONTENT)
    }

    test("contains a permit that fails, cancellations included") {
        val failures = listOf(IllegalStateException("broken"), CancellationException("foreign"))
        failures.forEach { failure ->
            val completing = Ticket()
            val permit = CountingPermit(failure)
            completing.hold(permit)
            completing.complete(OK)

            val releasing = Ticket()
            val released = CountingPermit(failure)
            releasing.hold(released)
            releasing.release()

            permit.completions.size shouldBe 1
            released.releases shouldBe 1
        }
    }
})
