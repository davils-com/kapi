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

package com.davils.kapi.mcp.protocol.server.internal

import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.server.fixture.objectOf
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.modelcontextprotocol.kotlin.sdk.shared.TransportSendOptions
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCEmptyMessage
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCNotification
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCRequest
import io.modelcontextprotocol.kotlin.sdk.types.RequestId
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val some: JsonObject = objectOf("""{"a":1}""")

private val number: JsonPrimitive = JsonPrimitive(1)

private val text: JsonPrimitive = JsonPrimitive("1")

private fun sentBy(use: suspend (Wire) -> Unit): suspend () -> List<Pair<Message, JsonPrimitive?>> = {
    val sent = mutableListOf<Pair<Message, JsonPrimitive?>>()
    use(Wire { message, relatedTo -> sent += message to relatedTo })
    sent
}

class SdkMessagesTest : FunSpec({
    test("a message is the same after the way through the SDK") {
        val messages = listOf(
            Message.Request(number, "a", some),
            Message.Request(text, "a", some),
            Message.Notification("a", some),
            Message.Answer(number, Outcome.Success(some)),
            Message.Answer(text, Outcome.Failure(ProtocolFailure(1, "b", JsonPrimitive(true)))),
            Message.Answer(JsonNull, Outcome.Failure(ProtocolFailure(1, "b"))),
        )
        messages.map { message -> SdkMessages.of(SdkMessages.of(message)) } shouldBe messages
    }

    test("a message without parameters has empty ones") {
        val nothing = JsonObject(emptyMap())
        SdkMessages.of(JSONRPCRequest(RequestId.NumberId(1), "a")) shouldBe Message.Request(number, "a", nothing)
        SdkMessages.of(JSONRPCNotification("a", JsonNull)) shouldBe Message.Notification("a", nothing)
    }

    test("a message that is none is a fault of the SDK") {
        shouldThrow<IllegalStateException> { SdkMessages.of(JSONRPCEmptyMessage) }
    }

    test("an answer belongs to its request, anything else to what the SDK says") {
        val sent = sentBy { wire ->
            wire.send(SdkMessages.of(Message.Answer(number, Outcome.Success(some))))
            wire.send(SdkMessages.of(Message.Notification("a", some)), TransportSendOptions(RequestId.StringId("1")))
            wire.send(SdkMessages.of(Message.Notification("a", some)))
            wire.send(SdkMessages.of(Message.Notification("a", some)), TransportSendOptions())
        }
        sent().map { [_, relatedTo] -> relatedTo } shouldBe listOf(number, text, null, null)
    }
})
