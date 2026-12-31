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

package com.davils.kapi.mcp.operation

import com.davils.kapi.mcp.core.call.CallOutcome
import com.davils.kapi.mcp.core.content.ResourceContents
import com.davils.kapi.mcp.core.reply.ResourceMissing
import com.davils.kapi.mcp.core.reply.ResourceReply
import com.davils.kapi.mcp.core.reply.ResourceResult
import com.davils.kapi.mcp.operation.fixture.Api
import com.davils.kapi.mcp.operation.fixture.BAD_REQUEST
import com.davils.kapi.mcp.operation.fixture.CREATED
import com.davils.kapi.mcp.operation.fixture.CREATE_PET
import com.davils.kapi.mcp.operation.fixture.FOUND
import com.davils.kapi.mcp.operation.fixture.GET_PET
import com.davils.kapi.mcp.operation.fixture.GONE
import com.davils.kapi.mcp.operation.fixture.LIST_PETS
import com.davils.kapi.mcp.operation.fixture.NOT_FOUND
import com.davils.kapi.mcp.operation.fixture.NO_CONTENT
import com.davils.kapi.mcp.operation.fixture.OK
import com.davils.kapi.mcp.operation.fixture.SERVER_ERROR
import com.davils.kapi.mcp.operation.fixture.answer
import com.davils.kapi.mcp.operation.fixture.objectOf
import com.davils.kapi.mcp.operation.fixture.texts
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.core.destination.DestinationRefusal
import com.davils.kapi.runtime.core.framing.FramingFailure
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.io.bytestring.encodeToByteString

private const val PET: String = """{"petId": 7}"""

private const val PLAIN: String = "text/plain; charset=utf-8"

private const val REX: String = "Rex"

private const val SHORT: Int = 3

private const val PNG: String = "image/png"

private const val LOGIN: String = "https://login.example.com"

private const val HOURS: String = "pets://hours"

private const val UNKNOWN_PET: String = """{"detail":"no such pet"}"""

private fun missing(status: Int): String = "The operation answered with the status $status"

private const val UNREACHABLE: String = "The API of the operation cannot be reached"

private const val UNCALLED: String = "The operation could not be called"

private const val INTERNAL: String = "10.0.0.7 refused"

private const val LIMIT: Int = 9

private val reasons: Map<CallFailure, String> = mapOf(
    CallFailure.ParameterRefused("tag") to "The argument tag cannot be sent",
    CallFailure.PathRefused("id") to "The argument id cannot be part of the path",
    CallFailure.TimedOut to "The operation did not answer in time",
    CallFailure.TooLarge(LIMIT.toLong()) to "The answer of the operation is larger than $LIMIT bytes",
    CallFailure.Unreachable(INTERNAL) to UNREACHABLE,
    CallFailure.Aborted(INTERNAL) to UNREACHABLE,
    CallFailure.Rejected(INTERNAL) to UNCALLED,
    CallFailure.Unsent(INTERNAL) to UNCALLED,
    CallFailure.CredentialMissing to UNCALLED,
    CallFailure.CredentialMalformed(INTERNAL) to UNCALLED,
    CallFailure.BaseUrlMissing to UNCALLED,
    CallFailure.DestinationRefused(DestinationRefusal.Scheme) to UNCALLED,
    CallFailure.TooManyRedirects(LIMIT) to UNCALLED,
    CallFailure.CrossOrigin to UNCALLED,
    CallFailure.Framing(FramingFailure.RecordTooLong) to UNCALLED,
    CallFailure.Encoding(coding = "gzip", reason = INTERNAL) to UNCALLED,
    CallFailure.ChannelsNotInstalled to UNCALLED,
    CallFailure.ChannelFramesUnbounded(LIMIT.toLong()) to UNCALLED,
    CallFailure.ChannelQueuesUnbounded to UNCALLED,
    CallFailure.ChannelSettingRefused(INTERNAL) to UNCALLED,
    CallFailure.HandshakeRefused(LIMIT) to UNCALLED,
)

class AnswerTest : FunSpec({
    context("a success") {
        test("in JSON is the structured result") {
            val result = Api { answer(OK, """{"id": 7}""") }.result(tool = GET_PET, arguments = PET)

            result.structured shouldBe objectOf("""{"id": 7}""")
            result.isError shouldBe false
        }

        test("that is no object is held by the member result") {
            val result = Api {
                answer(
                    status = OK,
                    content = "[1]",
                    type = "application/vnd.pets+json",
                )
            }.result(LIST_PETS)

            result.structured shouldBe objectOf("""{"result": [1]}""")
        }

        test("that breaks the schema of the result never reaches the model") {
            val outcome = Api { answer(OK, """{"id": "seven"}""") }.outcome(tool = GET_PET, arguments = PET)

            outcome.shouldBeInstanceOf<CallOutcome.Failed>()
        }

        test("in JSON that is no object, where nobody said so, is a text") {
            val result = Api { answer(OK, """"done"""") }.result(CREATE_PET)

            result.structured.shouldBeNull()
            result.texts() shouldContainExactly listOf(""""done"""")
        }

        test("as text is the content") {
            Api {
                answer(
                    status = OK,
                    content = REX,
                    type = PLAIN,
                )
            }.texts(CREATE_PET) shouldContainExactly listOf(REX)
            Api { answer(OK, REX, null) }.texts(CREATE_PET) shouldContainExactly listOf(REX)
            Api {
                answer(
                    status = OK,
                    content = "<a/>",
                    type = "image/svg+xml",
                )
            }.texts(CREATE_PET) shouldContainExactly listOf("<a/>")
        }

        test("without content says its status and where the result is") {
            Api { answer(NO_CONTENT) }.texts(CREATE_PET) shouldContainExactly listOf(missing(NO_CONTENT))
            Api { answer(CREATED, location = "/pets/9") }.texts(CREATE_PET) shouldContainExactly
                listOf("${missing(CREATED)}; the result is at /pets/9")
        }

        test("in bytes nobody can read is only described") {
            Api { answer(status = OK, content = "1234", type = PNG) }.texts(CREATE_PET) shouldContainExactly
                listOf("${missing(OK)} and 4 bytes of image/png")
        }

        test("that claims to be JSON and is none is a failure") {
            Api { answer(OK, "{") }.failure(CREATE_PET) shouldContainExactly
                listOf("${missing(OK)} and content that is no valid JSON")
        }
    }

    context("a failure") {
        test("of the arguments shows its content, one of the server only its status") {
            Api { answer(NOT_FOUND, UNKNOWN_PET) }.failure(tool = GET_PET, arguments = PET) shouldContainExactly
                listOf(missing(NOT_FOUND), UNKNOWN_PET)
            Api { answer(SERVER_ERROR, "at com.example.Secret") }.failure(
                tool = GET_PET,
                arguments = PET,
            ) shouldContainExactly
                listOf(missing(SERVER_ERROR))
            Api { answer(FOUND, "moved", location = LOGIN) }.failure(
                tool = GET_PET,
                arguments = PET,
            ) shouldContainExactly
                listOf(missing(FOUND))
        }

        test("shows as much as is set") {
            val quiet = Api({ showFailures { false } }) { answer(NOT_FOUND, UNKNOWN_PET) }
            val short = Api({ maxFailureLength = SHORT }) { answer(NOT_FOUND, UNKNOWN_PET) }
            val none = Api({ maxFailureLength = 0 }) { answer(NOT_FOUND, UNKNOWN_PET) }

            quiet.failure(tool = GET_PET, arguments = PET) shouldContainExactly listOf(missing(NOT_FOUND))
            short.failure(tool = GET_PET, arguments = PET) shouldContainExactly listOf(missing(NOT_FOUND), """{"d""")
            none.failure(tool = GET_PET, arguments = PET) shouldContainExactly listOf(missing(NOT_FOUND))
            listOf(-1, Int.MAX_VALUE).forEach { length ->
                shouldThrow<IllegalArgumentException> { Api({ maxFailureLength = length }) { answer(NO_CONTENT) } }
            }
        }

        test("in bytes nobody can read shows none of them") {
            Api {
                answer(
                    status = BAD_REQUEST,
                    content = "1234",
                    type = PNG,
                )
            }.failure(tool = GET_PET, arguments = PET) shouldContainExactly listOf(
                missing(BAD_REQUEST),
            )
        }

        test("of the call says what a model can do about it, and nothing about the network") {
            reasons.forEach { [failure, reason] ->
                Api { Exchange.Failed(failure) }.failure(
                    tool = GET_PET,
                    arguments = PET,
                ) shouldContainExactly listOf(reason)
            }
        }
    }

    context("a resource") {
        suspend fun read(uri: String, answer: Exchange): CallOutcome<ResourceReply> = Api { answer }.catalog.read(uri)

        suspend fun contents(uri: String, answer: Exchange): ResourceContents {
            val answered = read(uri, answer).shouldBeInstanceOf<CallOutcome.Answered<ResourceReply>>()
            return answered.reply
                .shouldBeInstanceOf<ResourceResult>()
                .contents
                .single()
        }

        test("is read under its URI, with the variables as arguments") {
            val api = Api { answer(status = OK, content = REX, type = PLAIN) }
            val outcome = api.catalog.read("pets://a%20b")

            outcome.shouldBeInstanceOf<CallOutcome.Answered<ResourceReply>>()
            api.call.path shouldBe "/pets/a%20b"
            contents(HOURS, answer(status = OK, content = "9 to 5", type = PLAIN)) shouldBe
                ResourceContents.Text(uri = HOURS, text = "9 to 5", mediaType = PLAIN)
        }

        test("in bytes keeps them") {
            contents(HOURS, answer(OK, REX, null)) shouldBe
                ResourceContents.Text(uri = HOURS, text = REX, mediaType = null)
            contents(HOURS, answer(status = OK, content = "1234", type = PNG)) shouldBe
                ResourceContents.Binary(uri = HOURS, bytes = "1234".encodeToByteString(), mediaType = PNG)
        }

        test("that does not exist is unknown, not a failure") {
            listOf(NOT_FOUND, GONE).forEach { status ->
                read("pets://9", answer(status)) shouldBe CallOutcome.Unknown
            }
            ResourceMissing.toString() shouldBe "ResourceMissing"
        }

        test("that fails names no reason of the API") {
            read(HOURS, answer(SERVER_ERROR, "at com.example.Secret")).shouldBeInstanceOf<CallOutcome.Failed>()
            read(HOURS, Exchange.Failed(CallFailure.TimedOut)).shouldBeInstanceOf<CallOutcome.Failed>()
        }
    }
})
