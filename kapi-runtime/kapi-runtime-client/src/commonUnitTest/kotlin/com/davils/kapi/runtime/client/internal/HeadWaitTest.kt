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

package com.davils.kapi.runtime.client.internal

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class HeadWaitTest : FunSpec({
    test("ends a wait whose head never arrives as silence") {
        shouldThrow<SilenceTimeoutException> { HeadWait(10.milliseconds).within { awaitCancellation() } }
    }

    test("passes on a cancellation of the engine, which is no silence") {
        val failure = shouldThrow<CancellationException> {
            HeadWait(1.minutes).within { throw CancellationException("engine closed") }
        }

        failure.message shouldBe "engine closed"
    }

    test("is cancelled with its caller, which is no silence either") {
        withTimeoutOrNull(10.milliseconds) { HeadWait(1.minutes).within { awaitCancellation() } } shouldBe null
    }

    test("passes on a failure of the exchange as it is") {
        val failure = shouldThrow<IllegalStateException> { HeadWait(1.minutes).within { error("broken") } }

        failure.message shouldBe "broken"
    }
})
