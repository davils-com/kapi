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

import com.davils.kapi.mcp.protocol.client.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.modelcontextprotocol.kotlin.sdk.types.GetTaskPayloadResult
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCEmptyMessage
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val some: JsonObject = objectOf("""{"a":1.50}""")

private val number: JsonPrimitive = JsonPrimitive(1)

private val text: JsonPrimitive = JsonPrimitive("1")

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
        messages.map { message -> SdkMessages.of(SdkMessages.of(message, null)) } shouldBe messages
    }

    test("a result of the application is taken as it is") {
        SdkMessages.resultOf(GetTaskPayloadResult(some)) shouldBe some
    }

    test("a message that is none is a fault of the SDK") {
        shouldThrow<IllegalStateException> { SdkMessages.of(JSONRPCEmptyMessage) }
    }
})
