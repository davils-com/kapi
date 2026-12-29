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

import com.davils.kapi.runtime.server.ServerSettingsBuilder
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.PROBE
import com.davils.kapi.runtime.server.fixture.abandonedOverHttp2
import com.davils.kapi.runtime.server.fixture.answerOf
import com.davils.kapi.runtime.server.fixture.connected
import com.davils.kapi.runtime.server.fixture.onNetty
import com.davils.kapi.runtime.server.fixture.statusLineOf
import com.davils.kapi.runtime.server.operation
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.reply
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldStartWith
import io.ktor.http.ContentType
import io.ktor.server.response.respondText
import io.ktor.server.routing.accept
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import kotlinx.coroutines.CompletableDeferred
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val CRLF: String = "\r\n"

private const val PART: String = "part"

private const val USER: String = "/users/{id}"

private fun posted(length: Int): String = listOf(
    "POST $PROBE HTTP/1.1",
    "Host: localhost",
    "Content-Type: application/octet-stream",
    "Content-Length: $length",
    "",
    PART,
).joinToString(CRLF)

private fun wanted(path: String, method: String = "GET"): String =
    listOf("$method $path HTTP/1.1", "Host: localhost", "", "").joinToString(CRLF)

private fun reading(arrived: CompletableDeferred<Unit>): Operation =
    Operation(name = "probe", method = "POST", path = PROBE) { request ->
        arrived.complete(Unit)
        val input = request.input()
        val content = input.bytes(isRequired = true)
        content?.let { reply(OK) } ?: input.refused()
    }

private fun echo(path: String, name: String): Operation =
    Operation(name = name, method = "GET", path = path) { request ->
        reply(OK) { text(name + request.pathParameters.values.joinToString("|", prefix = ":")) }
    }

private val single: ServerSettingsBuilder.() -> Unit = {
    limits {
        maxConcurrentRequests = 1
        maxBodyStall = 1.minutes
    }
}

class NettyRequestTest : FunSpec({
    context("a body on Netty") {
        test("that stalls ends with 408 and gives its place back").config(timeout = 20.seconds) {
            val settings: ServerSettingsBuilder.() -> Unit = {
                limits {
                    maxConcurrentRequests = 1
                    maxBodyStall = 200.milliseconds
                }
            }
            onNetty(settings = settings, routes = { operation(reading(CompletableDeferred())) }) { port ->
                val answer = connected(port, posted(PART.length + 1)) { input -> answerOf(input) }

                answer shouldStartWith "HTTP/1.1 408"
                answer shouldContain ServerCodes.TOO_SLOW
                statusLineOf(port, posted(PART.length)) shouldContain " 200 "
            }
        }

        test("gives its place back once the HTTP/2 connection broke").config(timeout = 30.seconds) {
            val arrived = CompletableDeferred<Unit>()

            onNetty(settings = single, routes = { operation(reading(arrived)) }) { port ->
                abandonedOverHttp2(port = port, path = PROBE, part = PART) {
                    arrived.await()
                    statusLineOf(port, posted(PART.length)) shouldContain " 503 "
                }

                eventually(10.seconds) { statusLineOf(port, posted(PART.length)) shouldContain " 200 " }
            }
        }
    }

    context("a path on Netty") {
        val fixed = echo(path = "/users/root", name = "fixed")
        val user = echo(path = USER, name = "user")

        test("finds the fixed operation in every spelling").config(timeout = 20.seconds) {
            onNetty(routes = {
                operation(user)
                operation(fixed)
            }) { port ->
                listOf("/users/root", "/users/%72oot", "/%75sers/roo%74").forEach { path ->
                    connected(port, wanted(path)) { input -> answerOf(input) } shouldEndWith "fixed:"
                }
            }
        }

        test("finds the fixed operation whatever else the application routes").config(timeout = 20.seconds) {
            onNetty(routes = {
                route("/users") { accept(ContentType.Text.Plain) { get { call.respondText("plain") } } }
                get("/users/{id}/own") { call.respondText("own") }
                operation(user)
                operation(fixed)
            }) { port ->
                mapOf("/users/%72oot" to "fixed:", "/%75sers/other" to "user:other", "/users/a/own" to "own")
                    .forEach { [path, body] ->
                        connected(port, wanted(path)) { input -> answerOf(input) } shouldEndWith body
                    }
            }
        }

        test("leaves an encoded slash and an encoded comma in the value").config(timeout = 20.seconds) {
            onNetty(routes = {
                operation(user)
                operation(fixed)
            }) { port ->
                mapOf("a%2Froot" to "a/root", "root%2F" to "root/", "%2C" to ",").forEach { [sent, value] ->
                    connected(port, wanted("/users/$sent")) { input -> answerOf(input) } shouldEndWith "user:$value"
                }
            }
        }

        test("with an empty segment reaches no operation").config(timeout = 20.seconds) {
            onNetty(routes = { operation(user) }) { port ->
                listOf("/users//sessions", "//users/a", "/users//").forEach { path ->
                    statusLineOf(port, wanted(path)) shouldContain " 404 "
                }
            }
        }
    }
})
