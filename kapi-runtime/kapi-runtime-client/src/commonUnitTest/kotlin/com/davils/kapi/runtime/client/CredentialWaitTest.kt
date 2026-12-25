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

package com.davils.kapi.runtime.client

import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.CredentialPlacement
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.call.SecurityUse
import com.davils.kapi.runtime.client.call.Timeout
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.fixture.Exchanges
import com.davils.kapi.runtime.client.fixture.StallingTokens
import com.davils.kapi.runtime.client.fixture.unauthorized
import com.davils.kapi.runtime.client.stream.StreamEvent
import com.davils.kapi.runtime.client.stream.lines
import com.davils.kapi.runtime.core.security.Secret
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.toList
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val SCHEME: String = "oauth"

private val short: Duration = 100.milliseconds

private val long: Duration = 1.minutes

private val orders: Call = apiCall(operation = "orders", method = "GET") {
    path("/orders")
    security(listOf(SecurityUse(SCHEME, CredentialPlacement.Bearer)))
}

private fun limited(first: Secret?, limit: Duration = short): ClientSettingsBuilder.() -> Unit = {
    timeout = Timeout(request = limit)
    credentials = credentials { scheme(SCHEME, StallingTokens(first)) }
}

class CredentialWaitTest : FunSpec({
    context("credentials that do not come within the time of the call") {
        test("end the call as timed out before anything is sent").config(timeout = 20.seconds) {
            val exchanges = Exchanges(configure = limited(first = null))

            exchanges.execute(orders) shouldBe Exchange.Failed(CallFailure.TimedOut)
            exchanges.requests shouldBe emptyList()
        }

        test("end a stream as timed out as well").config(timeout = 20.seconds) {
            val exchanges = Exchanges(configure = limited(first = null))

            val events = exchanges.withClient { client -> client.lines(orders).toList() }

            events shouldBe listOf(StreamEvent.Ended(Exchange.Failed(CallFailure.TimedOut)))
        }

        test("leave the call with its 401 when they are only refreshed").config(timeout = 20.seconds) {
            val clock = TestTimeSource()
            val waiting = limited(first = Secret("t1"), limit = long)
            val exchanges = Exchanges(
                configure = {
                    waiting()
                    timeSource = clock
                },
            ) {
                clock += long
                unauthorized()
            }

            exchanges.execute(orders).shouldBeInstanceOf<Exchange.Answered>().status shouldBe
                HttpStatusCode.Unauthorized.value
        }
    }
})
