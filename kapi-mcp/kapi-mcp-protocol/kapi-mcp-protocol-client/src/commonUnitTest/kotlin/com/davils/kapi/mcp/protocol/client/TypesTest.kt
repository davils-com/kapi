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

package com.davils.kapi.mcp.protocol.client

import com.davils.kapi.mcp.protocol.client.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlin.time.Duration.Companion.seconds

class TypesTest : FunSpec({
    test("failures compare by what they hold") {
        val refused = AskFailure.Refused(ProtocolFailure.INTERNAL)
        refused.hashCode() shouldBe AskFailure.Refused(ProtocolFailure.INTERNAL).hashCode()
        refused shouldNotBe AskFailure.Refused(ProtocolFailure(1, "other"))
        refused.equals("refused") shouldBe false
        refused.toString() shouldBe "Refused(ProtocolFailure(-32603))"

        val undelivered = AskFailure.Undelivered("lost")
        undelivered.hashCode() shouldBe AskFailure.Undelivered("lost").hashCode()
        undelivered shouldNotBe AskFailure.Undelivered("late")
        undelivered.equals("lost") shouldBe false
        undelivered.toString() shouldBe "Undelivered(lost)"
    }

    test("no text shows more than who it is") {
        val party = Party(name = "notes", version = "1")
        val nothing = objectOf("{}")
        val profile = ClientProfile(
            client = party,
            capabilities = nothing,
            mode = NegotiationMode.Automatic,
            probeTimeout = 1.seconds,
            openTimeout = 1.seconds,
        )
        profile.toString() shouldBe "ClientProfile($party, Automatic)"

        val introductions = listOf(party, null).map { server ->
            ServerIntroduction(version = "1", server = server, capabilities = nothing, instructions = "not shown")
        }
        introductions.map(ServerIntroduction::toString) shouldBe
            listOf("ServerIntroduction(1, $party)", "ServerIntroduction(1, nameless)")
    }
})
