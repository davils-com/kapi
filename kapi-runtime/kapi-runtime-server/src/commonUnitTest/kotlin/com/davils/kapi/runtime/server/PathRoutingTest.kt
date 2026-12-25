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

import com.davils.kapi.runtime.core.parameter.ParameterFormat
import com.davils.kapi.runtime.core.parameter.ParameterStyle
import com.davils.kapi.runtime.server.fixture.OK
import com.davils.kapi.runtime.server.fixture.answerToCut
import com.davils.kapi.runtime.server.fixture.onCio
import com.davils.kapi.runtime.server.fixture.probe
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.reply
import com.davils.kapi.runtime.server.request.ParameterType
import com.davils.kapi.runtime.server.request.Place
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.ktor.http.ContentType
import io.ktor.server.application.install
import io.ktor.server.response.respondText
import io.ktor.server.routing.IgnoreTrailingSlash
import io.ktor.server.routing.Route
import io.ktor.server.routing.accept
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import kotlinx.serialization.builtins.serializer
import kotlin.time.Duration.Companion.seconds

private const val GET: String = "GET"

private const val DELETE: String = "DELETE"

private const val NOT_FOUND: String = "404"

private const val BAD_REQUEST: String = "400"

private const val FIXED: String = "fixed"

private const val USER: String = "/users/{id}"

private const val ROOT: String = "/users/root"

private const val ENCODED_ROOT: String = "/users/%72oot"

private const val ITEMS: String = "/items/{ids}"

private val ids: ParameterFormat = ParameterFormat("ids", ParameterStyle.Simple, isExploded = false)

private val text: ParameterType<String> = ParameterType(String.serializer(), isQuoted = true)

private val fixed: Operation = Operation(name = FIXED, method = GET, path = ROOT) { reply(OK) { text(FIXED) } }

private val sensitive: Operation =
    Operation(name = "deleteUser", method = DELETE, path = USER) { request -> reply(OK) { text("$request") } }

private fun echo(path: String): Operation = Operation(name = path, method = GET, path = path) { request ->
    reply(OK) { text(request.pathParameters.values.joinToString("|")) }
}

private fun Route.users() {
    operation(echo(USER))
    operation(fixed)
}

private suspend fun answer(port: Int, path: String, method: String = GET): String {
    val lines = listOf("$method $path HTTP/1.1", "Host: localhost", "Connection: close", "", "")
    val answered = answerToCut(port, lines.joinToString("\r\n"))
    val status = answered.substringAfter(' ').substringBefore(' ')
    val body = answered.substringAfter("\r\n\r\n")
    return body.takeIf { status == "$OK" } ?: "$status $body"
}

private suspend fun answers(vararg paths: String, routes: Route.() -> Unit): List<String> {
    val found = mutableListOf<String>()
    onCio(routes = routes) { port -> paths.forEach { path -> found += answer(port, path) } }
    return found
}

class PathRoutingTest : FunSpec({
    context("a fixed path next to one with a parameter") {
        test("is found in every spelling").config(timeout = 20.seconds) {
            answers(ROOT, ENCODED_ROOT, "/%75sers/roo%74", "/users/other") { users() } shouldBe
                listOf(FIXED, FIXED, FIXED, "other")
        }

        test("is found in every spelling whatever else the application routes").config(timeout = 20.seconds) {
            val routes: Route.() -> Unit = {
                route("/users") { accept(ContentType.Text.Plain) { get { call.respondText("plain") } } }
                get("/users/{id}/own") { call.respondText("own") }
                route("/api") { users() }
                users()
            }

            answers(ENCODED_ROOT, "/api$ENCODED_ROOT", "/users/a/own", routes = routes) shouldBe
                listOf(FIXED, FIXED, "own")
        }

        test("leaves an encoded slash and an encoded comma in the value").config(timeout = 20.seconds) {
            answers("/users/a%2Froot", "/users/root%2F", "/users/%2C") { users() } shouldBe
                listOf("a/root", "root/", ",")
        }
    }

    context("a segment with several parameters") {
        test("gives each of them its value and refuses a path that lacks one").config(timeout = 20.seconds) {
            answers("/files/report.pdf", "/files/a%2Eb", "/files/anything", "/files/.pdf") {
                operation(echo("/files/{name}.{kind}"))
            }.map { found -> found.substringBefore(' ') } shouldBe listOf("report|pdf", "a|b", NOT_FOUND, NOT_FOUND)
            answers("/reports/2026-12") { operation(echo("/reports/{year}-{month}")) } shouldBe listOf("2026|12")
        }

        test("does not hide an operation it does not match, and the closer template wins").config(
            timeout = 20.seconds,
        ) {
            answers("/files/42", "/files/a.json", "/files/a.b") {
                operation(echo("/files/{name}.{kind}"))
                operation(echo("/files/{id}"))
                operation(echo("/files/{file}.json"))
            } shouldBe listOf("42", "a", "a|b")
        }
    }

    test("a parameter whose name ends in dots is no wildcard").config(timeout = 20.seconds) {
        val [deep, flat] = answers("/archive/2026/12/a.txt", "/archive/2026") { operation(echo("/archive/{path...}")) }

        deep shouldContain NOT_FOUND
        flat shouldBe "2026"
    }

    test("a path with an empty segment reaches no operation").config(timeout = 20.seconds) {
        onCio(transport = { install(IgnoreTrailingSlash) }, routes = { operation(sensitive) }) { port ->
            listOf("/users//sessions", "//users/a", "/users//").forEach { path ->
                answer(port, path, method = DELETE) shouldContain NOT_FOUND
            }
            answer(port, "/users/a/", method = DELETE) shouldContain "deleteUser"
        }
    }

    test("a slash at the end is matched as it was declared").config(timeout = 20.seconds) {
        val found = answers("/pets/", "/pets", "/cats", "/cats/") {
            operation(echo("/pets/"))
            operation(echo("/cats"))
        }

        found.map { answer -> answer.substringBefore(' ') } shouldBe listOf("", NOT_FOUND, "", NOT_FOUND)
    }

    test("a value that is no percent-encoded UTF-8 is refused and named").config(timeout = 20.seconds) {
        answers("/users/%ff", "/users/%fe") { operation(echo(USER)) }.forEach { answer ->
            answer shouldContain BAD_REQUEST
            answer shouldContain """"path":"path.id""""
        }
    }

    test("a list of the path is split before it is decoded").config(timeout = 20.seconds) {
        val list = probe(path = ITEMS, method = GET) { input ->
            input.items(place = Place.Path, format = ids, type = text, isRequired = true)
        }

        answers("/items/a%2Cb,c%20d") { operation(list) } shouldBe listOf("[a,b, c d]")
    }
})
