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

package com.davils.kapi.runtime.server.request

import com.davils.kapi.runtime.server.fixture.BodyProbe
import com.davils.kapi.runtime.server.fixture.bodyReaders
import com.davils.kapi.runtime.server.fixture.cutRequest
import com.davils.kapi.runtime.server.fixture.onNetty
import com.davils.kapi.runtime.server.fixture.sendAndClose
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val patience: Duration = 10.seconds

class NettyTruncatedBodyTest : FunSpec({
    bodyReaders.forEachIndexed { index, [type, part, read] ->
        test("a body of $type that ends before its declared length is incomplete on Netty as well, reader $index") {
            val probe = BodyProbe(read)

            onNetty(routes = { operation(probe.operation) }) { port ->
                sendAndClose(port, cutRequest(type, part)) { withTimeout(patience) { probe.started.await() } }
                withTimeout(patience) { probe.outcome.await() } shouldBe ServerCodes.INCOMPLETE
            }
        }
    }
})
