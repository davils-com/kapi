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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.mcp.protocol.client.internal

import com.davils.kapi.mcp.protocol.client.AskFailure
import com.davils.kapi.mcp.protocol.client.fixture.Peer
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class HandshakesTest : FunSpec({
    test("a conversation that is over is not tried again, one nobody understands is") {
        val willing = Peer(hints = { true })

        Handshakes.isDue(AskFailure.Closed, willing) shouldBe false
        listOf(AskFailure.Unusable, AskFailure.TimedOut).forEach { failure ->
            Handshakes.isDue(failure, willing) shouldBe true
        }
    }
})
