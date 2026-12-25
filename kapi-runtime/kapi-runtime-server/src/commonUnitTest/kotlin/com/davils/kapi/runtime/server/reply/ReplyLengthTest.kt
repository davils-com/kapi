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

package com.davils.kapi.runtime.server.reply

import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.answerToCut
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.request.Request
import com.davils.kapi.runtime.server.security.ApiKeyAuthorizer
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration.Companion.seconds

private const val CRLF: String = "\r\n"

private const val HEAD: String = "HEAD"

private const val GET: String = "GET"

private const val KEY: String = "key"

private const val CONTENT: String = "the document"

private const val DECLARED: Long = 7L

private const val STATUS: String = "HTTP/1.1 "

private fun wire(method: String): String =
    listOf("$method $PROBE HTTP/1.1", "Host: localhost", "", "").joinToString(CRLF)

private fun operationOf(method: String, handler: suspend (Request) -> Reply): Operation =
    Operation(name = "probe$method", method = method, path = PROBE, handler = handler)

private fun streamed(vararg chunks: String): Reply = reply(HttpStatus.OK) {
    val content = chunks.map(String::encodeToByteString)
    stream(MediaType.OctetStream, content.asFlow(), DECLARED)
}

private fun occurrencesOf(part: String, text: String): Int = text.windowed(part.length).count { found -> found == part }

class ReplyLengthTest : FunSpec({
    context("the reply to HEAD") {
        val replies = listOf(
            reply(HttpStatus.OK) { text(CONTENT) },
            reply(HttpStatus.OK) {
                val content = CONTENT.encodeToByteString()
                stream(MediaType.OctetStream, flowOf(content), content.size.toLong())
            },
        )

        test("has the length of its content but none of it").config(timeout = 20.seconds) {
            replies.forEach { found ->
                onCio(routes = {
                    operation(operationOf(HEAD) { found })
                    operation(operationOf(GET) { found })
                }) { port ->
                    val answers = answerToCut(port, wire(HEAD) + wire(GET))

                    occurrencesOf(part = STATUS, text = answers) shouldBe 2
                    answers.substringBefore(CRLF + CRLF) shouldContain "Content-Length: ${CONTENT.length}"
                    answers.substringAfter(CRLF + CRLF) shouldContain "HTTP/1.1 200"
                    occurrencesOf(part = CONTENT, text = answers) shouldBe 1
                }
            }
        }

        test("is empty when the server refuses the request").config(timeout = 20.seconds) {
            val keyed = listOf(listOf(SchemeUse(KEY, CredentialSource.Header("X-Key"))))
            val guarded = Operation(name = "probe", method = HEAD, path = PROBE, security = keyed) {
                reply(HttpStatus.OK)
            }

            onCio(settings = { authorizer(KEY, ApiKeyAuthorizer { null }) }, routes = { operation(guarded) }) { port ->
                val answer = answerToCut(port, wire(HEAD))

                answer shouldContain "HTTP/1.1 401"
                answer shouldEndWith CRLF + CRLF
            }
        }

        test("never runs the producer of a stream without a length").config(timeout = 20.seconds) {
            val produced = Job()
            val events = reply(HttpStatus.OK) { events { produced.cancel() } }

            onCio(routes = { operation(operationOf(HEAD) { events }) }) { port ->
                answerToCut(port, wire(HEAD)) shouldEndWith CRLF + CRLF
            }
            produced.isActive shouldBe true
        }
    }

    context("a stream with a length") {
        test("never sends more, and the connection carries no other reply").config(timeout = 20.seconds) {
            onCio(routes = { operation(operationOf(GET) { streamed("line 1\n", "line 2\n") }) }) { port ->
                val answers = answerToCut(port, wire(GET) + wire(GET))

                occurrencesOf(part = STATUS, text = answers) shouldBeLessThanOrEqualTo 1
                answers shouldNotContain "line 2"
            }
        }

        test("that ends too early closes the connection").config(timeout = 20.seconds) {
            onCio(routes = { operation(operationOf(GET) { streamed("new\n") }) }) { port ->
                val answers = answerToCut(port, wire(GET) + wire(GET))

                occurrencesOf(part = STATUS, text = answers) shouldBeLessThanOrEqualTo 1
            }
        }
    }
})
