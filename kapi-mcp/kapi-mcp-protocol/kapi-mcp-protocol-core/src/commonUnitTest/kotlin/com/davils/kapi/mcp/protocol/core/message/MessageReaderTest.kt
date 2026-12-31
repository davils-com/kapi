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

package com.davils.kapi.mcp.protocol.core.message

import com.davils.kapi.mcp.protocol.core.fixture.objectOf
import com.davils.kapi.mcp.protocol.core.fixture.value
import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val THOUSAND: Long = 1_000

private const val LONGEST: Int = 256

private const val DEEP: Int = 10_000

private const val OTHER_CODE: Int = 7

private val reader: MessageReader = MessageReader(Codecs.Default)

private val nothing: JsonObject = JsonObject(emptyMap())

private fun refusal(text: String): Message.Answer =
    reader.read(text).shouldBeInstanceOf<Outcome.Failure<Message.Answer>>().failure

private fun codeOf(text: String): Int {
    val outcome = refusal(text).outcome.shouldBeInstanceOf<Outcome.Failure<ProtocolFailure>>()
    return outcome.failure.code
}

private fun rpc(members: String): String = """{"jsonrpc":"2.0",$members}"""

class MessageReaderTest : FunSpec({
    context("a message") {
        test("is read by what it holds") {
            reader.read(rpc(""""id":1,"method":"m","params":{"a":1}""")).value() shouldBe
                Message.Request(JsonPrimitive(1), "m", objectOf("""{"a":1}"""))
            reader.read(rpc(""""method":"m"""")).value() shouldBe Message.Notification("m", nothing)
            reader.read(rpc(""""id":"a","result":{}""")).value() shouldBe
                Message.Answer(JsonPrimitive("a"), Outcome.Success(nothing))
            val failure = ProtocolFailure(code = OTHER_CODE, message = "no", data = JsonPrimitive(true))
            reader.read(rpc(""""id":1,"error":{"code":7,"message":"no","data":true}""")).value() shouldBe
                Message.Answer(JsonPrimitive(1), Outcome.Failure(failure))
        }

        test("that nobody could read has no id") {
            reader.read(rpc(""""id":null,"error":{"code":7,"message":"no"}""")).value() shouldBe
                Message.Answer(JsonNull, Outcome.Failure(ProtocolFailure(OTHER_CODE, "no")))
        }

        test("has one id however it is written") {
            listOf("1000", "1e3", "10E2").forEach { id ->
                val request = reader.read(rpc(""""id":$id,"method":"m"""")).value() as Message.Request
                request.id shouldBe JsonPrimitive(THOUSAND)
            }
            val negative = reader.read(rpc(""""id":-0,"method":"m"""")).value() as Message.Request
            negative.id shouldBe JsonPrimitive(0L)
        }
    }

    context("what is no message") {
        test("is refused with the id it names") {
            refusal("""{"id":"a","method":"m"}""").id shouldBe JsonPrimitive("a")
            refusal("""{"id":[],"method":"m"}""").id shouldBe JsonNull
        }

        test("is no JSON, or too deep to be read") {
            codeOf("{") shouldBe ErrorCodes.PARSE
            codeOf("[".repeat(DEEP) + "]".repeat(DEEP)) shouldBe ErrorCodes.PARSE
        }

        test("is refused for what is wrong with it") {
            val texts = listOf(
                "1",
                "[]",
                """{"method":"m"}""",
                """{"jsonrpc":2.0,"method":"m"}""",
                rpc(""""id":1.5,"method":"m""""),
                rpc(""""id":true,"method":"m""""),
                rpc(""""id":null,"method":"m""""),
                rpc(""""id":null,"result":{}"""),
                rpc(""""id":"${"a".repeat(LONGEST + 1)}","method":"m""""),
                rpc(""""method":"""""),
                rpc(""""method":1"""),
                rpc(""""method":"${"m".repeat(LONGEST + 1)}""""),
                rpc(""""method":"m","params":[]"""),
                rpc(""""id":1"""),
                rpc(""""id":1,"result":{},"error":{"code":1,"message":""}"""),
                rpc(""""result":{}"""),
                rpc(""""id":1,"result":[]"""),
                rpc(""""id":1,"error":[]"""),
                rpc(""""id":1,"error":{"code":"1","message":""}"""),
                rpc(""""id":1,"error":{"message":""}"""),
                rpc(""""id":1,"error":{"code":1}"""),
            )
            texts.forEach { text -> codeOf(text) shouldBe ErrorCodes.INVALID_REQUEST }
        }
    }

    context("a message as text") {
        test("shows no parameter and no result") {
            val secret = objectOf("""{"token":"secret"}""")
            val messages = listOf(
                Message.Request(JsonPrimitive(1), "m", secret),
                Message.Notification("m", secret),
                Message.Answer(JsonPrimitive(1), Outcome.Success(secret)),
                Message.Answer(JsonPrimitive(1), Outcome.Failure(ProtocolFailure(1, "secret", secret))),
            )
            messages.forEach { message -> message.toString() shouldNotContain "secret" }
        }

        test("as JSON reads back as itself") {
            val messages = listOf(
                Message.Request(JsonPrimitive("x"), "m", objectOf("""{"a":[1]}""")),
                Message.Notification("m", nothing),
                Message.Answer(JsonPrimitive(1), Outcome.Success(nothing)),
                Message.Answer(JsonPrimitive(1), Outcome.Failure(ProtocolFailure(1, "no"))),
            )
            messages.forEach { message -> reader.read(message.toJson().toString()).value() shouldBe message }
        }
    }
})
