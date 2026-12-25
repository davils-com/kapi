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

package com.davils.kapi.runtime.server.admission

import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.problemOf
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.fixture.serveOne
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kapi.runtime.server.security.Authorizer
import com.davils.kore.core.concurrency.Criticality
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeByteArray
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val UNAVAILABLE: Int = 503

private const val SERVER_ERROR: Int = 500

private const val HEADERS_TOO_LARGE: Int = 431

private const val FIRST_REFUSAL: Int = 400

private const val LAST_REFUSAL: Int = 599

private const val FEWEST_HEADERS: Int = 4

private const val EXTRA_HEADERS: Int = 8

private const val BODY_LENGTH: Int = 4_096

private const val LONGEST_VALUE: Int = 65_536

private const val RETRY_AFTER: String = "Retry-After"

private const val REJECTION: String = "X-Rejection"

private const val OVERLOAD: String = "overload"

private const val WAIT: String = "2"

private const val SECRET: String = "Bearer secret-token"

private const val POST: String = "POST"

private val handlerTime: Duration = 20.milliseconds

private val bodyTime: Duration = 500.milliseconds

private val outside: List<Int> = listOf(FIRST_REFUSAL - 1, LAST_REFUSAL + 1, OK, 0, -1)

private val signalled: List<Pair<String, String>> = listOf(RETRY_AFTER to WAIT, REJECTION to OVERLOAD)

private val overloaded: AdmissionDecision = AdmissionDecision.Rejected(status = UNAVAILABLE, headers = signalled)

private val hostile: List<Pair<String, String>> = listOf(
    "Bad Name" to "v",
    "" to "v",
    "X-Split" to "a\r\nSet-Cookie: stolen=1",
    "X-Null" to "a\u0000b",
    "Content-Type" to "text/html",
    "Content-Length" to "0",
    "Transfer-Encoding" to "chunked",
    "X-Long" to "v".repeat(n = LONGEST_VALUE + 1),
)

private fun admitting(permit: AdmissionPermit): OperationAdmission =
    OperationAdmission { _, _, _ -> AdmissionDecision.Admitted(permit) }

private fun counting(counter: MutableList<Unit>): suspend (Request) -> Reply = {
    counter += Unit
    reply(OK)
}

class OperationAdmissionTest : FunSpec({
    context("an admission that rejects") {
        test("answers with its status, its header fields and a problem before the handler runs") {
            val handled = mutableListOf<Unit>()
            val admission = RecordingAdmission { overloaded }
            serveOne(handler = counting(handled), settings = { admission(admission) }) {
                val response = client.post(PROBE) { setBody("x".repeat(n = BODY_LENGTH)) }

                response.status.value shouldBe UNAVAILABLE
                response.headers[RETRY_AFTER] shouldBe WAIT
                response.headers[REJECTION] shouldBe OVERLOAD
                problemOf(response).code shouldBe ServerCodes.NOT_ADMITTED
            }

            handled.size shouldBe 0
            admission.seen.size shouldBe 1
        }

        test("is asked only once the header fields passed the limits of the server") {
            val admission = RecordingAdmission { overloaded }
            val settings: ServerSettingsBuilder.() -> Unit = {
                admission(admission)
                limits { maxHeaders = FEWEST_HEADERS }
            }
            serveOne(handler = { reply(OK) }, settings = settings) {
                val response = client.post(PROBE) {
                    repeat(times = EXTRA_HEADERS) { index -> header(key = "X-Extra-$index", value = "value") }
                }

                response.status.value shouldBe HEADERS_TOO_LARGE
            }

            admission.seen.size shouldBe 0
        }
    }

    context("an admission that admits") {
        test("sees the operation, its criticality and whether it streams, the masked header fields and the peer") {
            val admission = RecordingAdmission { AdmissionDecision.Admitted(RecordingPermit()) }
            val marked = Operation(
                name = "watch",
                method = POST,
                path = PROBE,
                criticality = Criticality.SheddablePlus,
                isStreaming = true,
            ) { reply(OK) }
            serve(settings = { admission(admission) }, routes = { operation(marked) }) {
                val response = client.post(PROBE) { header(key = "Authorization", value = SECRET) }

                response.status.value shouldBe OK
            }
            val [operation, headers, peer] = admission.seen.single()

            operation.criticality shouldBe Criticality.SheddablePlus
            operation.isStreaming shouldBe true
            headers["authorization"] shouldBe SECRET
            headers.toString() shouldNotContain "secret-token"
            peer.certificates.size shouldBe 0
        }

        test("completes the permit once with the status of the reply and the time the handler took") {
            val permit = RecordingPermit()
            val handler: suspend (Request) -> Reply = {
                delay(handlerTime)
                reply(OK)
            }
            serveOne(handler = handler, settings = { admission(admitting(permit)) }) {
                client.post(PROBE).status.value shouldBe OK
            }
            val [duration, status] = permit.completions.single()

            status shouldBe OK
            duration shouldBeGreaterThanOrEqualTo handlerTime
            permit.releases shouldBe 0
        }

        test("leaves out the time the handler waited for the body") {
            val permit = RecordingPermit()
            val read: suspend (Request) -> Reply = { request ->
                request.input().bytes(isRequired = true)
                reply(OK)
            }
            serveOne(handler = read, settings = { admission(admitting(permit)) }) {
                val body = ByteChannel()
                coroutineScope {
                    val sender = launch {
                        delay(bodyTime)
                        body.writeByteArray(ByteArray(BODY_LENGTH))
                        body.flushAndClose()
                    }
                    client.post(PROBE) { setBody(body) }.status.value shouldBe OK
                    sender.join()
                }
            }

            permit.completions.single().first shouldBeLessThan bodyTime / 2
        }

        test("completes the permit with zero handler time when the input is refused") {
            val permit = RecordingPermit()
            val refusing: suspend (Request) -> Reply = { request ->
                delay(handlerTime)
                request.input().refused()
            }
            serveOne(handler = refusing, settings = { admission(admitting(permit)) }) {
                client.post(PROBE).status.value shouldBe FIRST_REFUSAL
            }

            permit.completions.single().first shouldBe Duration.ZERO
        }

        test("completes the permit with zero handler time when the server answers without the handler") {
            val permit = RecordingPermit()
            val settings: ServerSettingsBuilder.() -> Unit = {
                admission(admitting(permit))
                authorizer("oauth", Authorizer.DenyAll)
            }
            val guarded = Operation(
                name = "guarded",
                method = POST,
                path = PROBE,
                security = listOf(listOf(SchemeUse("oauth", CredentialSource.Bearer))),
            ) { reply(OK) }
            serve(settings = settings, routes = { operation(guarded) }) {
                client.post(PROBE).status.value shouldNotBe OK
            }

            permit.completions.single().first shouldBe Duration.ZERO
        }

        test("completes the permit when the handler fails, with the status of the problem") {
            val permit = RecordingPermit()
            serveOne(handler = { error("broken") }, settings = { admission(admitting(permit)) }) {
                client.post(PROBE).status.value shouldBe SERVER_ERROR
            }

            permit.completions.single().second shouldBe SERVER_ERROR
        }
    }

    context("an admission that fails") {
        test("refuses the request with an internal problem instead of letting it pass") {
            val handled = mutableListOf<Unit>()
            val failing = OperationAdmission { _, _, _ -> error("broken admission") }
            serveOne(handler = counting(handled), settings = { admission(failing) }) {
                val response = client.post(PROBE)

                response.status.value shouldBe SERVER_ERROR
                problemOf(response).code shouldBe ServerCodes.INTERNAL
            }

            handled.size shouldBe 0
        }
    }

    context("a server without an admission") {
        test("serves every request as before") {
            serveOne(handler = { reply(OK) }) {
                repeat(times = EXTRA_HEADERS) { client.post(PROBE).status.value shouldBe OK }
            }
        }
    }

    context("a rejection") {
        test("takes a status from 400 to 599 and refuses one outside") {
            AdmissionDecision.Rejected(FIRST_REFUSAL).status shouldBe FIRST_REFUSAL
            AdmissionDecision.Rejected(LAST_REFUSAL).status shouldBe LAST_REFUSAL
            outside.forEach { status ->
                shouldThrow<IllegalArgumentException> { AdmissionDecision.Rejected(status) }
            }
        }

        test("takes 16 header fields and refuses the seventeenth") {
            val most = List(AdmissionDecision.Rejected.MAX_HEADERS) { index -> "X-Field-$index" to "v" }
            val rejected = AdmissionDecision.Rejected(status = UNAVAILABLE, headers = most)

            rejected.headers.size shouldBe AdmissionDecision.Rejected.MAX_HEADERS
            shouldThrow<IllegalArgumentException> {
                AdmissionDecision.Rejected(status = UNAVAILABLE, headers = most + ("X-Field-x" to "v"))
            }
        }

        test("refuses a header field that is malformed, splits the response or is written by the server") {
            hostile.forEach { field ->
                shouldThrow<IllegalArgumentException> {
                    AdmissionDecision.Rejected(status = UNAVAILABLE, headers = listOf(field))
                }
            }
        }

        test("is a value, and an admission is equal only with the same permit") {
            val permit = RecordingPermit()
            val same = AdmissionDecision.Rejected(status = UNAVAILABLE, headers = signalled)

            overloaded shouldBe same
            overloaded.hashCode() shouldBe same.hashCode()
            overloaded shouldNotBe AdmissionDecision.Rejected(UNAVAILABLE)
            overloaded.toString() shouldBe "Rejected(503, headers=2)"
            AdmissionDecision.Admitted(permit) shouldBe AdmissionDecision.Admitted(permit)
            AdmissionDecision.Admitted(permit).hashCode() shouldBe permit.hashCode()
            AdmissionDecision.Admitted(permit) shouldNotBe AdmissionDecision.Admitted(RecordingPermit())
            AdmissionDecision.Admitted(permit).toString() shouldContain "Admitted"
            AdmissionDecision.Admitted(permit).equals(permit) shouldBe false
            overloaded.equals(UNAVAILABLE) shouldBe false
            overloaded shouldNotBe AdmissionDecision.Rejected(status = FIRST_REFUSAL, headers = signalled)
        }
    }
})
