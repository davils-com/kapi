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

package com.davils.kapi.mcp.client.internal.listening

import com.davils.kapi.mcp.client.fixture.LISTEN
import com.davils.kapi.mcp.client.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.json.SubscriptionJson
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.request.SubscriptionFilter
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonPrimitive

private const val OPEN: Int = 3

private const val LATER: Int = 4

class ReceiptsTest : FunSpec({
    val filter = SubscriptionFilter(setOf("notifications/tools/list_changed"), listOf("a:1"))
    val params = SubscriptionJson.write(filter)

    fun stamped(id: Int) = SubscriptionJson.stamped(params, JsonPrimitive(id))

    test("a confirmation counts for the question it names, and only while that one is open") {
        val receipts = Receipts()
        val heard = mutableListOf<SubscriptionFilter>()
        receipts.awaiting(filter, heard::add) {
            receipts.sent(Message.Notification(LISTEN, params))
            receipts.sent(Message.Request(JsonPrimitive(1), "tools/list", params))
            receipts.sent(Message.Request(JsonPrimitive(2), LISTEN, objectOf("""{"notifications":{}}""")))
            receipts.arrived(stamped(id = 2))
            receipts.sent(Message.Request(JsonPrimitive(OPEN), LISTEN, params))
            receipts.sent(Message.Request(JsonPrimitive(LATER), LISTEN, params))
            receipts.arrived(stamped(LATER))
            receipts.arrived(objectOf("""{"_meta":{"io.modelcontextprotocol/subscriptionId":$OPEN}}"""))
            heard shouldBe emptyList()
            receipts.arrived(stamped(OPEN))
        }
        receipts.arrived(stamped(OPEN))
        heard shouldBe listOf(filter)
    }
})
