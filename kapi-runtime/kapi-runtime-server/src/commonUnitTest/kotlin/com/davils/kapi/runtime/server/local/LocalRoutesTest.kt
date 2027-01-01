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

package com.davils.kapi.runtime.server.local

import com.davils.kapi.runtime.core.framing.ServerSentEvent
import com.davils.kapi.runtime.core.negotiation.MediaRange
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.server.ApiServer
import com.davils.kapi.runtime.server.admission.AdmissionDecision
import com.davils.kapi.runtime.server.admission.RecordingAdmission
import com.davils.kapi.runtime.server.apiServer
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.OperationRateLimit
import com.davils.kapi.runtime.server.operation.Routes
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.principal.currentPrincipal
import com.davils.kore.core.principal.principal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.builtins.serializer
import kotlin.time.Duration.Companion.minutes

private const val TRACE: String = "X-Trace"

private const val BYTES: String = "bytes"

private const val WHOAMI: String = "whoami"

private const val SECRET: String = "secret"

private const val OK: Int = 200

private const val INVALID: Int = 400

private const val LIMITED: Int = 429

private const val FAILED: Int = 500

private const val REJECTED: Int = 503

private const val MANY: Int = 1_000

private const val ECHO: String = "echo"

private const val SMALL: Int = 16

internal fun routesOf(vararg served: Operation): Routes = object : Routes {
    override val operations: List<Operation> = served.toList()
}

internal fun Outcome<LocalReply, LocalFailure>.reply(): LocalReply =
    shouldBeInstanceOf<Outcome.Success<LocalReply>>().value

internal fun LocalReply.text(): String = content.decodeToString()

private fun Outcome<LocalReply, LocalFailure>.said(): String = reply().text()

private val one: ServerSentEvent = ServerSentEvent("one")

private val echo: Operation = Operation(name = ECHO, method = "POST", path = "/echo/{id}") { request ->
    val input = request.input()
    val content = input.bytes(isRequired = false, mediaTypes = listOf(MediaRange.Json))
    val parts = listOf(
        request.pathParameters.getValue("id"),
        request.query.joinToString { [name, value] -> "$name=$value" },
        request.headers[TRACE],
        request.scheme,
        request.authority,
        content?.decodeToString(),
    )
    input.refused().takeUnless { input.isValid } ?: reply(OK) { text(parts.joinToString("|")) }
}

private fun request(
    path: String = "/echo/a%20b",
    rawQuery: String? = "q=%C3%A4&q=2",
    body: String = "{}",
): LocalRequest = LocalRequest(
    operation = ECHO,
    method = "POST",
    path = path,
    rawQuery = rawQuery,
    headers = listOf(TRACE to "t", "Content-Type" to "application/json"),
    body = body.encodeToByteString(),
)

private fun local(server: ApiServer = apiServer(), vararg operations: Operation): LocalRoutes =
    LocalRoutes(server = server, routes = routesOf(*operations), schemes = emptyMap())

private fun operationOf(name: String, handler: suspend () -> Reply): Operation =
    Operation(name = name, method = "GET", path = "/$name") { handler() }

private suspend fun LocalRoutes.get(name: String, maxBytes: Int = MANY): Outcome<LocalReply, LocalFailure> =
    serve(LocalRequest(operation = name, method = "GET", path = "/$name"), maxBytes)

class LocalRoutesTest : FunSpec({
    context("a request inside the process") {
        test("reaches the handler as one over HTTP does") {
            val echoed = local(operations = arrayOf(echo))
            val reply = echoed.serve(request(), MANY).reply()
            reply.status shouldBe OK
            reply.text() shouldBe "a b|q=ä, q=2|t|https|localhost|{}"
        }

        test("reaches the operation it names and no other") {
            val routes = local(operations = arrayOf(echo))
            val requests = listOf(
                LocalRequest(operation = "none", method = "POST", path = "/echo/a"),
                LocalRequest(operation = ECHO, method = "GET", path = "/echo/a"),
            )
            requests.forEach { request -> routes.serve(request, MANY) shouldBe Outcome.Failure(LocalFailure.Unknown) }
        }

        test("is refused for what is wrong with it") {
            val routes = local(operations = arrayOf(echo))
            routes.serve(request(rawQuery = "q=%ZZ"), MANY).reply().status shouldBe INVALID
            routes.serve(request(path = "/echo/%FF"), MANY).reply().status shouldBe INVALID
        }

        test("shows its operation and no value") {
            request().toString() shouldBe """LocalRequest(POST, "echo")"""
        }
    }

    context("the checks of the server") {
        test("admit or reject it") {
            val admission = RecordingAdmission { AdmissionDecision.Rejected(REJECTED) }
            val routes = local(apiServer { admission(admission) }, echo)
            routes.serve(request(), MANY).reply().status shouldBe REJECTED
            admission.seen.single().second[TRACE] shouldBe "t"
        }

        test("hold its place until it leaves") {
            runTest {
                val started = CompletableDeferred<Unit>()
                val slow = operationOf("slow") {
                    if (started.complete(Unit)) awaitCancellation()
                    reply(OK)
                }
                val routes = local(apiServer { limits { maxConcurrentRequests = 1 } }, slow)
                val running = launch { routes.get("slow") }
                started.await()
                routes.get("slow").reply().status shouldBe REJECTED
                running.cancelAndJoin()
                routes.get("slow").reply().status shouldBe OK
            }
        }
    }

    context("an answer") {
        test("is kept whatever its kind") {
            val served = local(
                operations = arrayOf(
                    operationOf("empty") { reply(OK) { header(name = "X-A", value = "b") } },
                    operationOf("json") { reply(OK) { json(String.serializer(), "a") } },
                    operationOf("stream") { reply(OK) { events { send(one) } } },
                ),
            )
            val empty = served.get("empty").reply()
            empty.content shouldBe ByteString()
            empty.toString() shouldBe "LocalReply(200, 0 bytes)"
            empty.headers shouldBe listOf("X-A" to "b")
            val json = served.get("json").reply()
            json.text() shouldBe "\"a\""
            json.headers shouldBe listOf("Content-Type" to "application/json")
            val stream = served.get("stream").reply()
            stream.text() shouldBe "data: one\n\n"
        }

        test("is no longer than the caller takes") {
            val served = local(
                operations = arrayOf(
                    operationOf(BYTES) {
                        reply(OK) { bytes(MediaType.Json, "x".repeat(SMALL + 1).encodeToByteString()) }
                    },
                    operationOf("endless") { reply(OK) { events { while (true) send(one) } } },
                ),
            )
            listOf(BYTES, "endless").forEach { name ->
                served.get(name, SMALL) shouldBe Outcome.Failure(LocalFailure.TooLarge)
            }
            served.get(BYTES, SMALL + 1).reply().status shouldBe OK
        }

        test("that breaks off is none") {
            val served = local(operations = arrayOf(operationOf("broken") { reply(OK) { events { error(SECRET) } } }))
            served.get("broken") shouldBe Outcome.Failure(LocalFailure.Broken)
        }

        test("that breaks off before or after somebody reads it is none") {
            val silent = operationOf("silent") { reply(OK) { events { error(SECRET) } } }
            val begun = operationOf("begun") {
                reply(OK) {
                    events {
                        send(one)
                        error(SECRET)
                    }
                }
            }
            val served = local(operations = arrayOf(silent, begun))
            listOf("silent", "begun").forEach { name ->
                served.get(name) shouldBe Outcome.Failure(LocalFailure.Broken)
                withContext(Eager) { served.get(name) } shouldBe Outcome.Failure(LocalFailure.Broken)
            }
        }

        test("hides why a handler failed") {
            val routes = local(operations = arrayOf(operationOf("failing") { error(SECRET) }))
            val failed = routes.get("failing").reply()
            failed.status shouldBe FAILED
            failed.text().contains(SECRET) shouldBe false
        }
    }

    test("a handler acts as whoever the origin vouches for") {
        val whoami = operationOf(WHOAMI) {
            val caller = currentPrincipal()?.id ?: "none"
            reply(OK) { text(caller) }
        }
        val routes = local(operations = arrayOf(whoami))
        routes.get(WHOAMI).said() shouldBe "none"
        withContext(LocalOrigin.Vouched(principal("ada"), emptySet())) {
            routes.get(WHOAMI).said() shouldBe "ada"
        }
    }

    test("an operation with a limit of its own counts every way in") {
        val counted = Operation(
            name = "counted",
            method = "GET",
            path = "/counted",
            rateLimit = OperationRateLimit(requests = 1, per = 1.minutes),
        ) { reply(OK) }
        val server = apiServer()
        val first = LocalRoutes(server, routesOf(counted), emptyMap())
        val second = LocalRoutes(server, routesOf(counted), emptyMap())
        listOf(first, second).map { routes -> routes.get("counted").reply().status } shouldBe listOf(OK, LIMITED)
    }
})
