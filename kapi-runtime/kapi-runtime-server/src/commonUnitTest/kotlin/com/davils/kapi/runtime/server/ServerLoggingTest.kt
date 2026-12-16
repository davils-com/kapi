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

package com.davils.kapi.runtime.server

import com.davils.kapi.runtime.server.admission.AdmissionDecision
import com.davils.kapi.runtime.server.admission.OperationAdmission
import com.davils.kapi.runtime.server.fixture.JSON
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.RecordingLogger
import com.davils.kapi.runtime.server.fixture.probe
import com.davils.kapi.runtime.server.fixture.probing
import com.davils.kapi.runtime.server.fixture.serve
import com.davils.kapi.runtime.server.fixture.serveOne
import com.davils.kapi.runtime.server.operation.CredentialSource
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.SchemeUse
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kapi.runtime.server.security.Authorization
import com.davils.kapi.runtime.server.security.Authorizer
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.time.Duration.Companion.minutes

private const val SERVER: String = "server"

private const val SCHEME: String = "token"

private const val SECRET: String = "secret-token-value"

private const val FLOOD: Int = 9

private const val UNAVAILABLE: Int = 503

private const val UNAUTHORIZED: Int = 401

private const val INTERNAL: Int = 500

private const val FORBIDDEN: Int = 403

private const val AUTHORIZATION: String = "Authorization"

private const val BEARER: String = "Bearer $SECRET"

private const val UNAUTHORIZED_MESSAGE: String = "The server refused a request whose caller it could not authorize."

private const val FAILED_MESSAGE: String = "A handler of the server failed unexpectedly."

private const val STATUS: String = "http.response.status_code"

private val guarded: Operation = Operation(
    name = "guarded",
    method = "GET",
    path = PROBE,
    security = listOf(listOf(SchemeUse(SCHEME, CredentialSource.Bearer))),
) { reply(OK) }

private fun RecordingLogger.messages(): List<String> = records.map { written -> written.event.message }

private fun RecordingLogger.single(message: String): RecordingLogger.Written =
    records.single { written -> written.event.message == message }

private suspend fun overloadedOnce(logger: RecordingLogger) {
    val entered = CompletableDeferred<Unit>()
    val gate = CompletableDeferred<Unit>()
    val handler: suspend (Request) -> Reply = {
        entered.complete(Unit)
        gate.await()
        reply(OK)
    }
    val settings: ServerSettingsBuilder.() -> Unit = {
        this.logger = logger
        limits { maxConcurrentRequests = 1 }
    }
    serveOne(handler = handler, settings = settings) {
        coroutineScope {
            val first = async { client.post(PROBE) }
            entered.await()
            client.post(PROBE).status.value shouldBe UNAVAILABLE
            gate.complete(Unit)
            first.await().status.value shouldBe OK
        }
    }
}

class ServerLoggingTest : FunSpec({
    test("writes a request that is not what the document declares, without its body") {
        val logger = RecordingLogger()
        val operation = probe { input -> input.body(deserializer = Note.serializer(), isRequired = true) }

        probing(operation, settings = { this.logger = logger }) {
            client.post(PROBE) {
                header(key = "Content-Type", value = JSON)
                setBody("""{"wrong":"$SECRET"}""")
            }
        }

        val record = logger.single("The server refused a request that is not what the document declares.")
        record.logger shouldBe SERVER
        record.level shouldBe LogLevel.Info
        record.fields["kapi.operation"] shouldBe "\"probe\""
        record.fields[STATUS] shouldBe "400"
        record.toString() shouldNotContain SECRET
    }

    test("writes a caller it could not authorize, without the token it sent") {
        val logger = RecordingLogger()

        serve(settings = {
            this.logger = logger
            authorizer(SCHEME, Authorizer.DenyAll)
        }, routes = { operation(guarded) }) {
            val response = client.get(PROBE) { header(key = AUTHORIZATION, value = BEARER) }
            response.status.value shouldBe UNAUTHORIZED
        }

        val record = logger.single(UNAUTHORIZED_MESSAGE)
        record.level shouldBe LogLevel.Warn
        record.fields[STATUS] shouldBe "401"
        record.toString() shouldNotContain SECRET
        record.toString() shouldNotContain AUTHORIZATION
    }

    test("writes a request its rate limit refuses, at its powers of two") {
        val logger = RecordingLogger()

        serveOne(handler = { reply(OK) }, settings = {
            this.logger = logger
            rateLimit(requests = 1, per = 1.minutes)
        }) {
            repeat(FLOOD + 1) { client.post(PROBE) }
        }

        val refused = logger.records.filter { written -> written.event.message.startsWith("A rate limit") }
        val counts = refused.map { written -> written.fields["kapi.occurrences"] }
        counts shouldContainExactly listOf("1", "2", "4", "8")
        refused.first().fields["kapi.rate_limit.key"] shouldBe "\"Caller\""
    }

    test("writes a request refused because the server serves as many as it may at once") {
        val logger = RecordingLogger()

        overloadedOnce(logger)

        logger.messages() shouldContainExactly
            listOf("The server refused a request because it serves as many as it may at once.")
    }

    test("writes a request its admission refuses, as by x-kapi-criticality") {
        val logger = RecordingLogger()
        val admission = OperationAdmission { _, _, _ -> AdmissionDecision.Rejected(status = UNAVAILABLE) }

        serveOne(handler = { reply(OK) }, settings = {
            this.logger = logger
            admission(admission)
        }) {
            client.post(PROBE).status.value shouldBe UNAVAILABLE
        }

        val record = logger.single("The admission of the server refused a request.")
        record.fields[STATUS] shouldBe "503"
    }

    test("writes a handler that fails unexpectedly as an error, by the type of its failure only") {
        val logger = RecordingLogger()

        serveOne(handler = { error(SECRET) }, settings = { this.logger = logger }) {
            client.post(PROBE).status.value shouldBe INTERNAL
        }

        val record = logger.single(FAILED_MESSAGE)
        record.level shouldBe LogLevel.Error
        record.fields["error.type"] shouldBe "\"IllegalStateException\""
        record.toString() shouldNotContain SECRET
    }

    test("writes a caller its authorizer forbids the operation with 403") {
        val logger = RecordingLogger()
        val forbidding = Authorizer { Authorization.Forbidden() }

        serve(settings = {
            this.logger = logger
            authorizer(SCHEME, forbidding)
        }, routes = { operation(guarded) }) {
            val response = client.get(PROBE) { header(key = AUTHORIZATION, value = BEARER) }
            response.status.value shouldBe FORBIDDEN
        }

        logger.single(UNAUTHORIZED_MESSAGE).fields[STATUS] shouldBe "403"
    }

    test("writes a failure whose type has no name as unknown") {
        val logger = RecordingLogger()
        val nameless = object : IllegalStateException() {}

        serveOne(handler = { throw nameless }, settings = { this.logger = logger }) {
            client.post(PROBE).status.value shouldBe INTERNAL
        }

        logger.single(FAILED_MESSAGE).fields["error.type"] shouldBe "\"unknown\""
    }

    test("writes nothing for a request it serves") {
        val logger = RecordingLogger()

        serveOne(handler = { reply(OK) }, settings = { this.logger = logger }) {
            client.post(PROBE).status.value shouldBe OK
        }

        logger.records.shouldBeEmpty()
    }
})
