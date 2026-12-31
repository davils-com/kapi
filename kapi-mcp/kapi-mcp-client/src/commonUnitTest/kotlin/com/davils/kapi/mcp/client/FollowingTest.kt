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

package com.davils.kapi.mcp.client

import com.davils.kapi.mcp.client.fixture.Herald
import com.davils.kapi.mcp.client.fixture.Shop
import com.davils.kapi.mcp.client.fixture.failure
import com.davils.kapi.mcp.client.fixture.heard
import com.davils.kapi.mcp.client.fixture.value
import com.davils.kapi.mcp.client.pin.PinTrust
import com.davils.kapi.mcp.core.Contribution
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList

private const val SPACE: String = "far"

private const val INTERNAL: Int = -32_603

private const val METHOD_NOT_FOUND: Int = -32_601

private const val TOOLS: String = "tools/list_changed"

private fun namesIn(outcome: Outcome<Contribution, RemoteFailure>): List<String> {
    val contribution = outcome.value()
    return contribution.tools.map { tool -> tool.definition.name }
}

private fun Herald.trusting(): Connection = connected { pins { trust = PinTrust.Everything } }

class FollowingTest : FunSpec({
    test("a contribution follows the server") {
        val shop = Shop()
        val herald = Herald(answer = { asked -> shop.answer(asked) })
        val connection = herald.trusting()
        connection.contributions(SPACE).heard { contributions ->
            namesIn(contributions.receive()) shouldBe listOf("a")
            shop.tools = listOf("a", "b")
            herald.tell(TOOLS)
            namesIn(contributions.receive()) shouldBe listOf("a", "b")
            shop.failures = 1
            herald.tell(TOOLS)
            contributions.receive().failure() shouldBe RemoteFailure.Refused(INTERNAL, "no")
            namesIn(contributions.receive()) shouldBe listOf("a", "b")
            connection.close()
            contributions.receive().failure() shouldBe RemoteFailure.Closed
            contributions.receiveCatching().isClosed shouldBe true
        }
    }

    test("a server that cannot be heard is a failure until it can") {
        val shop = Shop()
        val herald = Herald(answer = { asked -> shop.answer(asked) }) { asked ->
            when (listeners.size == 1) {
                true -> refuse(asked, INTERNAL)
                false -> agree(asked)
            }
        }
        val connection = herald.trusting()
        connection.contributions(SPACE).heard { contributions ->
            contributions.receive().failure() shouldBe RemoteFailure.Refused(INTERNAL, "no")
            namesIn(contributions.receive()) shouldBe listOf("a")
        }
    }

    test("a server that tells of nothing contributes once") {
        val shop = Shop()
        val herald = Herald(capabilities = """{"tools":{}}""", answer = { asked -> shop.answer(asked) })
        val connection = herald.connected()
        val contributions = connection.contributions(SPACE).toList()
        contributions.map(::namesIn) shouldBe listOf(listOf("a"))
    }

    test("a list the server does not give is a failure, and the next change asks for it again") {
        val shop = Shop(refusal = METHOD_NOT_FOUND)
        shop.failures = 1
        val herald = Herald(answer = { asked -> shop.answer(asked) })
        val connection = herald.connected()
        connection.contributions(SPACE).heard { contributions ->
            contributions.receive().failure() shouldBe RemoteFailure.Refused(METHOD_NOT_FOUND, "no")
            herald.tell(TOOLS)
            namesIn(contributions.receive()) shouldBe listOf("a")
        }
    }

    test("a namespace nobody may have fails the flow") {
        val shop = Shop()
        val connection = Herald(answer = { asked -> shop.answer(asked) }).connected()
        shouldThrow<ValidationException> { connection.contributions("not valid").first() }
    }

    test("a resource of the server tells of its changes, if the server does") {
        val shop = Shop()
        val herald = Herald(answer = { asked -> shop.answer(asked) })
        val contribution = herald.connected().contribution(SPACE)
        val told = contribution.value().resources.single()
        told.updates.shouldNotBeNull().heard { updates ->
            updates.receive() shouldBe Unit
            herald.tell(name = "resources/updated", params = """{"uri":"${Shop.NOTE}"}""")
            updates.receive() shouldBe Unit
            herald.finish(herald.listeners.last())
            updates.receive() shouldBe Unit
        }
        val silent = Herald(capabilities = """{"resources":{}}""", answer = { asked -> shop.answer(asked) })
        val quiet = listOf(silent.connected(), herald.connected { listening { isEnabled = false } })
        quiet.forEach { connection ->
            val resources = connection.resources().value()
            resources.map { resource -> resource.updates } shouldBe listOf(null)
        }
    }
})
