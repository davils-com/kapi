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

package com.davils.kapi.mcp.server.endpoint

import com.davils.kapi.mcp.server.fixture.ACCEPTED
import com.davils.kapi.mcp.server.fixture.BAD_REQUEST
import com.davils.kapi.mcp.server.fixture.ECHO
import com.davils.kapi.mcp.server.fixture.FORBIDDEN
import com.davils.kapi.mcp.server.fixture.HANDSHAKE
import com.davils.kapi.mcp.server.fixture.HEADER_MISMATCH
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.INVALID_REQUEST
import com.davils.kapi.mcp.server.fixture.METHOD_NOT_ALLOWED
import com.davils.kapi.mcp.server.fixture.NOT_FOUND
import com.davils.kapi.mcp.server.fixture.OK
import com.davils.kapi.mcp.server.fixture.STATELESS
import com.davils.kapi.mcp.server.fixture.VERSION
import com.davils.kapi.mcp.server.fixture.accepting
import com.davils.kapi.mcp.server.fixture.answerOf
import com.davils.kapi.mcp.server.fixture.code
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.message
import com.davils.kapi.mcp.server.fixture.meta
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.sending
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val LIST: String = "tools/list"

private const val CALL: String = "tools/call"

private const val ORIGIN: String = "Origin"

private const val NAME: String = "Mcp-Name"

private const val TEXT: String = "Mcp-Param-Text"

private const val PARSE: Int = -32_700

private const val UNKNOWN_METHOD: Int = -32_601

private const val UNSUPPORTED_VERSION: Int = -32_022

private const val NOT_ACCEPTABLE: Int = 406

private const val UNSUPPORTED_TYPE: Int = 415

private const val BROKEN_BYTE: Int = 0xC3

private val echo: JsonObject = stateless(method = CALL, params = """{"name":"$ECHO","arguments":{"text":"hi"}}""")

private fun HttpRequestBuilder.replacing(name: String, value: String?) {
    headers.remove(name)
    value?.let { text -> header(key = name, value = text) }
}

private fun without(member: String): JsonObject {
    val params = objectOf("{}") + ("_meta" to JsonObject(meta - "io.modelcontextprotocol/$member"))
    return JsonObject(message(LIST) + ("params" to JsonObject(params)))
}

class RefusalTest : FunSpec({
    context("a body") {
        test("that is no message is refused before anything runs") {
            serve { client ->
                val expected = mapOf(
                    "{" to PARSE,
                    "[]" to INVALID_REQUEST,
                    """{"jsonrpc":"1.0","id":1,"method":"x"}""" to INVALID_REQUEST,
                    """{"jsonrpc":"2.0","id":null,"method":"x"}""" to INVALID_REQUEST,
                )
                expected.forEach { [text, code] ->
                    val response = client.post { sending(text) }
                    response.status.value shouldBe BAD_REQUEST
                    answerOf(response).code() shouldBe code
                }
            }
        }

        test("without anything in it is refused") {
            serve { client -> client.post { sending("") }.status.value shouldBe BAD_REQUEST }
        }

        test("with metadata that is none is refused") {
            serve { client ->
                val broken = message(method = "tools/list", params = """{"_meta":{"progressToken":[]}}""")
                val response = client.tell(broken)
                response.status.value shouldBe BAD_REQUEST
                answerOf(response).code() shouldBe INVALID_PARAMS
            }
        }

        test("that is no UTF-8 is refused") {
            serve { client ->
                val response = client.post {
                    accepting()
                    header(key = "Content-Type", value = "application/json")
                    setBody(byteArrayOf(BROKEN_BYTE.toByte(), 0))
                }
                response.status.value shouldBe BAD_REQUEST
                answerOf(response).code() shouldBe PARSE
            }
        }

        test("of another type is refused, and so is a client that cannot read the answer") {
            serve { client ->
                val typed = client.ask(echo) { replacing(name = "Content-Type", value = "text/plain") }
                typed.status.value shouldBe UNSUPPORTED_TYPE
                listOf("application/json", "text/event-stream").forEach { type ->
                    client.ask(echo) { replacing(name = "Accept", value = type) }.status.value shouldBe NOT_ACCEPTABLE
                }
                client.ask(echo) { replacing(name = "Accept", value = "*/*") }.status.value shouldBe OK
            }
        }
    }

    context("a header") {
        test("that contradicts the message is refused") {
            val changes = listOf(
                VERSION to HANDSHAKE,
                VERSION to null,
                "Mcp-Method" to LIST,
                "Mcp-Method" to null,
                NAME to "other",
                NAME to null,
                TEXT to "other",
                TEXT to null,
                NAME to "=?base64?!?=",
            )
            serve { client ->
                changes.forEach { [name, value] ->
                    val response = client.ask(echo) { replacing(name, value) }
                    response.status.value shouldBe BAD_REQUEST
                    answerOf(response).code() shouldBe HEADER_MISMATCH
                }
            }
        }

        test("may be written in Base64") {
            serve { client ->
                val response = client.ask(echo) {
                    replacing(name = NAME, value = "=?base64?dF9lY2hv?=")
                    replacing(name = TEXT, value = "=?base64?aGk=?=")
                }
                response.status.value shouldBe OK
            }
        }
    }

    context("the description of a request") {
        test("needs the capabilities of the client") {
            serve { client ->
                val response = client.ask(without("clientCapabilities"))
                response.status.value shouldBe BAD_REQUEST
                answerOf(response).code() shouldBe INVALID_PARAMS
                val unversioned = client.ask(without("protocolVersion"))
                answerOf(unversioned).code() shouldBe INVALID_PARAMS
            }
        }

        test("of an unknown version is answered with the known ones") {
            val changed = objectOf("""{"io.modelcontextprotocol/protocolVersion":"2030-01-01"}""")
            serve { client ->
                val response = client.ask(stateless(LIST, own = changed)) {
                    replacing(
                        name = VERSION,
                        value = "2030-01-01",
                    )
                }
                response.status.value shouldBe BAD_REQUEST
                val answer = answerOf(response)
                answer.code() shouldBe UNSUPPORTED_VERSION
                val data = answer.member("error").member("data")
                data["requested"] shouldBe JsonPrimitive("2030-01-01")
                data.getValue("supported").toString() shouldBe
                    """["2026-07-28","2025-11-25","2025-06-18","2025-03-26","2024-11-05"]"""
            }
        }
    }

    context("a method") {
        test("nobody knows is not found") {
            serve { client ->
                listOf("tools/none", "ping", "initialize").forEach { method ->
                    val response = client.ask(stateless(method))
                    response.status.value shouldBe NOT_FOUND
                    answerOf(response).code() shouldBe UNKNOWN_METHOD
                }
            }
        }

        test("of HTTP besides POST has no use without a session") {
            serve { client ->
                listOf(client.get { version() }, client.delete { version() }).forEach { response ->
                    response.status.value shouldBe METHOD_NOT_ALLOWED
                    response.headers["Allow"] shouldBe "POST"
                }
            }
        }
    }

    context("a message without an answer") {
        test("is taken when it is a notification") {
            serve { client ->
                val note = message(method = "notifications/cancelled", id = null)
                client.tell(note) { header(key = VERSION, value = STATELESS) }.status.value shouldBe ACCEPTED
            }
        }

        test("is refused when it answers nothing") {
            val answer = objectOf("""{"jsonrpc":"2.0","id":1,"result":{}}""")
            HandshakeMode.entries.forEach { mode ->
                serve(settings = { handshakes = mode }) { client ->
                    client.tell(answer).status.value shouldBe BAD_REQUEST
                }
            }
        }

        test("needs no session where there are none") {
            val note = message(method = "notifications/initialized", id = null)
            serve(settings = { handshakes = HandshakeMode.Refused }) { client ->
                client.tell(note).status.value shouldBe ACCEPTED
            }
        }
    }

    context("a web page") {
        test("reaches an open endpoint under none of its own names") {
            serve { client ->
                listOf("evil.example", "localhost.evil.example", "127.0.0.1.evil.example:80").forEach { host ->
                    client.ask(echo) { replacing(name = "Host", value = host) }.status.value shouldBe FORBIDDEN
                }
                listOf("localhost:8080", "127.0.0.1", "LocalHost").forEach { host ->
                    client.ask(echo) { replacing(name = "Host", value = host) }.status.value shouldBe OK
                }
            }
        }

        test("needs an origin the endpoint allows") {
            serve(settings = { origins = setOf("https://app.example") }) { client ->
                client.ask(echo) { header(key = ORIGIN, value = "https://evil.example") }.status.value shouldBe
                    FORBIDDEN
                client.ask(echo) { header(key = ORIGIN, value = "null") }.status.value shouldBe FORBIDDEN
                client.ask(echo) { header(key = ORIGIN, value = "https://app.example") }.status.value shouldBe OK
                client.ask(echo) { header(key = ORIGIN, value = "http://localhost") }.status.value shouldBe OK
            }
        }

        test("reaches the hosts an endpoint names") {
            serve(settings = { hosts = setOf("Tools.example") }) { client ->
                val named = client.ask(echo) { replacing(name = "Host", value = "tools.example") }
                named.status.value shouldBe OK
                client.ask(echo).status.value shouldBe FORBIDDEN
            }
        }
    }
})

private fun HttpRequestBuilder.version() {
    accepting()
    header(key = VERSION, value = STATELESS)
}
