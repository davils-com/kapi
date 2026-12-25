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

package com.davils.kapi.runtime.server.request

import com.davils.kapi.runtime.server.Kapi
import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.channel
import com.davils.kapi.runtime.server.channel.ChannelEndpoint
import com.davils.kapi.runtime.server.channel.MessageCodec
import com.davils.kapi.runtime.server.fixture.Note
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.RecordingLogger
import com.davils.kapi.runtime.server.fixture.answerOf
import com.davils.kapi.runtime.server.fixture.connected
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.reply
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.testing.runTestApplication
import kotlin.time.Duration.Companion.seconds

private const val BAD_REQUEST: Int = 400

private const val REFUSED: String = "HTTP/1.1 400"

private const val PROBLEM: String = "application/problem+json"

private const val CRLF: String = "\r\n"

private val notes: MessageCodec<Note> = MessageCodec(Note.serializer())

private val room: ChannelEndpoint<Note, Note> =
    ChannelEndpoint(name = "room", path = "/rooms/{roomId}", receive = notes, send = notes) { }

private fun reading(seen: MutableList<String>): Operation =
    Operation(name = "read", method = "GET", path = "/files/{name}") { request ->
        seen += request.pathParameters.getValue("name")
        reply(OK)
    }

private suspend fun asked(port: Int, target: String, vararg fields: String): String {
    val request = listOf("GET $target HTTP/1.1", "Host: localhost", *fields, "", "").joinToString(CRLF)
    return connected(port, request) { input -> answerOf(input) }
}

class BrokenQueryTest : FunSpec({
    test("a query with a broken percent encoding is refused with a problem, and the handler never runs")
        .config(timeout = 20.seconds) {
            val seen = mutableListOf<String>()
            val logger = RecordingLogger()
            val values = listOf("%zz", "100%", "%ff")

            onCio(settings = { this.logger = logger }, routes = { route("/v1") { operation(reading(seen)) } }) { port ->
                values.forEach { value ->
                    val answer = asked(port, "/v1/files/a?q=$value")

                    answer shouldStartWith REFUSED
                    answer shouldContain PROBLEM
                    answer shouldContain ServerCodes.INVALID
                    answer shouldContain """"path":"query""""
                }
            }

            seen.shouldBeEmpty()
            logger.records.first().fields["kapi.operation"] shouldBe "\"read\""
        }

    test("a broken query that is too long as well is refused as too long").config(timeout = 20.seconds) {
        val short: ServerSettingsBuilder.() -> Unit = { limits { maxQueryLength = 2 } }

        onCio(settings = short, routes = { operation(reading(mutableListOf())) }) { port ->
            asked(port, "/files/a?q=%zz") shouldContain ServerCodes.URI_TOO_LONG
        }
    }

    test("a channel refuses it the same way, with and without an upgrade").config(timeout = 20.seconds) {
        val target = "/rooms/1?q=%zz"

        onCio(routes = { channel(room) }) { port ->
            listOf(
                asked(port, target),
                asked(port, target, "Upgrade: websocket", "Connection: Upgrade"),
            ).forEach { answer ->
                answer shouldStartWith REFUSED
                answer shouldContain ServerCodes.INVALID
            }
        }
    }

    test("a route of the application keeps the answer of Ktor").config(timeout = 20.seconds) {
        onCio(routes = {
            operation(reading(mutableListOf()))
            get("/own") { call.respondText("own") }
        }) { port ->
            val answer = asked(port, "/own?q=%zz")

            answer shouldStartWith REFUSED
            answer shouldNotContain PROBLEM
        }
    }

    test("a failure that is no broken query keeps the answer of Ktor").config(timeout = 20.seconds) {
        val seen = mutableListOf<String>()
        val refusing: Application.() -> Unit = {
            intercept(ApplicationCallPipeline.Plugins) {
                if (call.request.headers["X-Refused"] != null) throw BadRequestException("refused")
            }
        }

        onCio(transport = refusing, routes = {
            operation(reading(seen))
            get("/own") { error("broken") }
        }) { port ->
            val refused = asked(port, "/files/a?q=1", "X-Refused: yes")
            val failed = asked(port, "/own?q=1")

            refused shouldStartWith REFUSED
            refused shouldNotContain PROBLEM
            failed shouldStartWith "HTTP/1.1 500"
            failed shouldNotContain PROBLEM
        }

        seen.shouldBeEmpty()
    }

    test("an application without routes keeps the answer of Ktor") {
        runTestApplication {
            application {
                install(Kapi)
                intercept(ApplicationCallPipeline.Plugins) { throw BadRequestException("refused") }
            }

            val response = client.get("/files/a?q=1")

            response.status.value shouldBe BAD_REQUEST
            response.bodyAsText() shouldNotContain PROBLEM
        }
    }
})
