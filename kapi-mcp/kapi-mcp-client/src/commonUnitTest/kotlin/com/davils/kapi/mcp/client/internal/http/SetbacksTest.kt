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

package com.davils.kapi.mcp.client.internal.http

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.fixture.Program
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.stream.StreamEvent
import com.davils.kapi.runtime.core.framing.FramingFailure
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val refusals: List<Int> = listOf(401, 403)

private const val BAD: Int = 400

private const val MISSING: Int = 404

class SetbacksTest : FunSpec({
    test("only what may be over soon is asked again") {
        val expected = mapOf(
            CallFailure.Unreachable("IOException") to true,
            CallFailure.TimedOut to true,
            CallFailure.Rejected("open") to true,
            CallFailure.CredentialMissing to false,
        )
        expected.forEach { [failure, isPassing] ->
            Setbacks.of(failure) shouldBe Setback(RemoteFailure.Unreachable(failure.toString()), isPassing)
        }
    }

    test("an answer that cannot be read is not asked for again") {
        val failures = listOf(
            CallFailure.TooLarge(1),
            CallFailure.Encoding(coding = "gzip", reason = "cut"),
            CallFailure.Framing(FramingFailure.NotUtf8),
        )
        failures.forEach { failure ->
            Setbacks.of(failure) shouldBe Setback(RemoteFailure.Malformed(failure.toString()))
        }
    }

    test("a status that says who may do what is settled whatever the answer says") {
        refusals.forEach { status -> Setbacks.isSettled(status, hasSession = false) shouldBe true }
        listOf(true, false).forEach { hasSession -> Setbacks.isSettled(MISSING, hasSession) shouldBe hasSession }
        Setbacks.isSettled(BAD, hasSession = true) shouldBe false
    }

    test("a stream that is none ends the question") {
        val reader = AnswerReader(
            request = Message.Request(id = JsonPrimitive(1), method = "ping", params = JsonObject(emptyMap())),
            settings = Program { null }.connected().settings,
            hasSession = false,
            deliver = { _, _ -> error("nothing arrived") },
        )
        reader.isDone(StreamEvent.Malformed("line")) shouldBe true
        reader.setback() shouldBe Setback(RemoteFailure.Malformed("line"))
        reader.setback() shouldBe null
    }
})
