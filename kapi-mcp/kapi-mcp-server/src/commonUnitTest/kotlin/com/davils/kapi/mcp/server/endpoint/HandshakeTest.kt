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

import com.davils.kapi.mcp.core.catalog.Catalog
import com.davils.kapi.mcp.server.fixture.ACCEPTED
import com.davils.kapi.mcp.server.fixture.ADA
import com.davils.kapi.mcp.server.fixture.BAD_REQUEST
import com.davils.kapi.mcp.server.fixture.BOB
import com.davils.kapi.mcp.server.fixture.COUNT
import com.davils.kapi.mcp.server.fixture.ECHO
import com.davils.kapi.mcp.server.fixture.HANDSHAKE
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.METHOD_NOT_ALLOWED
import com.davils.kapi.mcp.server.fixture.NOT_FOUND
import com.davils.kapi.mcp.server.fixture.NO_CONTENT
import com.davils.kapi.mcp.server.fixture.OK
import com.davils.kapi.mcp.server.fixture.SESSION
import com.davils.kapi.mcp.server.fixture.TOKENS
import com.davils.kapi.mcp.server.fixture.UNAVAILABLE
import com.davils.kapi.mcp.server.fixture.VERSION
import com.davils.kapi.mcp.server.fixture.Visitor
import com.davils.kapi.mcp.server.fixture.WAIT
import com.davils.kapi.mcp.server.fixture.Waiting
import com.davils.kapi.mcp.server.fixture.accepting
import com.davils.kapi.mcp.server.fixture.answerOf
import com.davils.kapi.mcp.server.fixture.bearer
import com.davils.kapi.mcp.server.fixture.by
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.code
import com.davils.kapi.mcp.server.fixture.handshake
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.message
import com.davils.kapi.mcp.server.fixture.messagesOf
import com.davils.kapi.mcp.server.fixture.resultOf
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.fixture.tokens
import com.davils.kapi.mcp.server.fixture.toolsOf
import com.davils.kapi.mcp.server.fixture.within
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.utils.io.readLine
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource

private const val CALL: String = "tools/call"

private const val LIST: String = "tools/list"

private const val LAST_EVENT: String = "Last-Event-ID"

private const val ID: String = "id: "

private const val INITIALIZED: String = "notifications/initialized"

private const val ECHOING: String = """{"name":"$ECHO","arguments":{"text":"hi"}}"""

private const val SPOKEN: String = "protocolVersion"

private const val EVENTS: Int = 4

private const val KEPT: Int = 10_000

private const val OLDER: String = "2025-06-18"

private const val METHOD_NOT_FOUND: Int = -32_601

private const val WAITING: String = """{"name":"$WAIT"}"""

private suspend fun Visitor.begin(block: HttpRequestBuilder.() -> Unit = {}): String {
    val response = tell(handshake, block = block)
    response.status.value shouldBe OK
    val session = response.headers[SESSION].shouldNotBeNull()
    val note = message(method = INITIALIZED, id = null)
    tell(note, session, block).status.value shouldBe ACCEPTED
    return session
}

private suspend fun Visitor.listen(session: String, last: String? = null): Int = preparedGet {
    accepting()
    header(key = SESSION, value = session)
    last?.let { id -> header(key = LAST_EVENT, value = id) }
}.execute { response -> response.status.value }

private suspend fun Visitor.end(session: String): Int = delete {
    accepting()
    header(key = SESSION, value = session)
}.status.value

private fun idsIn(text: String): List<String> {
    val lines = text.lines().filter { line -> line.startsWith(ID) }
    return lines.map { line -> line.removePrefix(ID) }
}

class HandshakeTest : FunSpec({
    context("a session") {
        test("begins with a handshake and answers from then on") {
            serve { client ->
                val response = client.tell(handshake)
                val result = resultOf(response)
                result.text(SPOKEN) shouldBe HANDSHAKE
                result.member("serverInfo").text("name") shouldBe "notes"
                result.text("instructions") shouldStartWith "Be brief."
                val session = client.begin()
                session shouldNotBe response.headers[SESSION]
                val listed = resultOf(client.tell(message(LIST), session))
                (listed.getValue("tools") as JsonArray).isEmpty() shouldBe false
                listed["resultType"] shouldBe null
                listed["ttlMs"] shouldBe null
            }
        }

        test("answers a call in a stream whose events have ids") {
            val params = """{"name":"$COUNT","_meta":{"progressToken":7}}"""
            serve { client ->
                val session = client.begin()
                val response = client.tell(message(CALL, params), session)
                messagesOf(response) shouldHaveSize EVENTS - 1
                val ids = idsIn(response.bodyAsText())
                ids shouldHaveSize EVENTS
                ids.toSet() shouldHaveSize EVENTS
            }
        }

        test("sends an older client no event without a message") {
            val older = message(
                method = "initialize",
                params = """{"protocolVersion":"$OLDER","capabilities":{},"clientInfo":{"name":"a","version":"1"}}""",
            )
            serve { client ->
                val begun = client.tell(older)
                resultOf(begun).text(SPOKEN) shouldBe OLDER
                val session = begun.headers[SESSION].shouldNotBeNull()
                val called = client.tell(message(method = CALL, params = ECHOING), session)
                idsIn(called.bodyAsText()) shouldHaveSize messagesOf(called).size
            }
        }

        test("answers a ping and names what is missing") {
            serve { client ->
                val session = client.begin()
                resultOf(client.tell(message("ping"), session)).isEmpty() shouldBe true
                val missing = client.tell(message("resources/read", params = """{"uri":"note://none"}"""), session)
                answerOf(missing).code() shouldBe INVALID_PARAMS
                answerOf(client.tell(message("tools/none"), session)).code() shouldBe METHOD_NOT_FOUND
                answerOf(client.tell(message("server/discover"), session)).code() shouldBe METHOD_NOT_FOUND
            }
        }

        test("is needed, known and spoken in its version") {
            serve { client ->
                val session = client.begin()
                client.tell(message(LIST)).status.value shouldBe BAD_REQUEST
                client.tell(message(LIST), "none").status.value shouldBe NOT_FOUND
                val other = client.tell(message(LIST), session) { header(key = VERSION, value = OLDER) }
                other.status.value shouldBe BAD_REQUEST
                val same = client.tell(message(LIST), session) { header(key = VERSION, value = HANDSHAKE) }
                same.status.value shouldBe OK
                client.tell(handshake, session).status.value shouldBe BAD_REQUEST
            }
        }

        test("ends when the client says so") {
            serve { client ->
                val session = client.begin()
                client.end(session) shouldBe NO_CONTENT
                client.end(session) shouldBe NOT_FOUND
                client.tell(message(LIST), session).status.value shouldBe NOT_FOUND
            }
        }

        test("that never came about leaves nothing behind") {
            val broken = message(method = "initialize", params = """{"protocolVersion":1}""")
            serve(settings = { sessions { maxSessions = 1 } }) { client ->
                client.tell(broken).headers[SESSION] shouldBe null
                client.begin()
            }
        }
    }

    context("the owner of a session") {
        test("is the only one who can use it") {
            serve(
                settings = { security(bearer()) },
                server = { authorizer(TOKENS, tokens) },
            ) { client ->
                val session = client.begin { by(ADA) }
                client.tell(message(LIST), session) { by(BOB) }.status.value shouldBe NOT_FOUND
                client.tell(message(LIST), session) { by(ADA) }.status.value shouldBe OK
            }
        }

        test("has only so many of them, and the server too") {
            serve(
                settings = {
                    security(bearer())
                    sessions {
                        maxSessions = 2
                        maxSessionsPerPrincipal = 1
                    }
                },
                server = { authorizer(TOKENS, tokens) },
            ) { client ->
                val session = client.begin { by(ADA) }
                val refused = client.tell(handshake) { by(ADA) }
                refused.status.value shouldBe UNAVAILABLE
                refused.headers["Retry-After"] shouldBe "60"
                client.begin { by(BOB) }
                client.tell(handshake) { by("guest") }.status.value shouldBe UNAVAILABLE
                client.delete {
                    accepting()
                    header(key = SESSION, value = session)
                    by(ADA)
                }
                client.begin { by(ADA) }
            }
        }

        test("loses it after a while without a word") {
            val time = TestTimeSource()
            serve(
                catalog = catalogOf { timeSource = time },
                settings = {
                    sessions {
                        maxSessions = 2
                        maxIdle = 5.minutes
                    }
                },
            ) { client ->
                val kept = client.begin()
                val left = client.begin()
                time += 4.minutes
                client.tell(message(LIST), kept).status.value shouldBe OK
                time += 2.minutes
                client.begin()
                client.tell(message(LIST), kept).status.value shouldBe OK
                client.tell(message(LIST), left).status.value shouldBe NOT_FOUND
                time += 6.minutes
                client.tell(message(LIST), kept).status.value shouldBe NOT_FOUND
            }
        }
    }

    context("a call in a session") {
        test("goes on without its client and is read later") {
            val waiting = Waiting()
            serve(waitingCatalog(waiting)) { client ->
                val session = client.begin()
                val first = client.firstEvent(session)
                waiting.started.await()
                waiting.cancelled.isCompleted shouldBe false
                waiting.released.complete(Unit)
                val resumed = client.get {
                    accepting()
                    header(key = SESSION, value = session)
                    header(key = LAST_EVENT, value = first)
                }
                resumed.status.value shouldBe OK
                resumed.bodyAsText() shouldContain "waited"
            }
        }

        test("is read again only as long as the server keeps it") {
            listOf(KEPT to OK, 0 to BAD_REQUEST).forEach { [length, status] ->
                serve(settings = { sessions { maxReplayLength = length } }) { client ->
                    val session = client.begin()
                    val answered = client.tell(message(method = CALL, params = ECHOING), session)
                    val first = idsIn(answered.bodyAsText()).first()
                    client.listen(session, last = first) shouldBe status
                }
            }
        }

        test("runs once per id") {
            val waiting = Waiting()
            serve(waitingCatalog(waiting)) { client ->
                val session = client.begin()
                client.firstEvent(session)
                waiting.started.await()
                client.tell(message(LIST), session).status.value shouldBe BAD_REQUEST
                client.tell(message(LIST, id = "2"), session).status.value shouldBe OK
            }
        }

        test("is refused once the session has too many open requests") {
            val waiting = Waiting()
            serve(waitingCatalog(waiting), settings = { sessions { maxRequests = 1 } }) { client ->
                val session = client.begin()
                client.firstEvent(session)
                waiting.started.await()
                val refused = client.tell(message(LIST, id = "2"), session)
                refused.status.value shouldBe UNAVAILABLE
                refused.headers["Retry-After"] shouldBe "60"
                client.tell(message(LIST, id = "3"), client.begin()).status.value shouldBe OK
            }
        }

        test("ends when the client cancels it") {
            val waiting = Waiting()
            serve(waitingCatalog(waiting)) { client ->
                coroutineScope {
                    val session = client.begin()
                    val asked = async { client.tell(message(method = CALL, params = WAITING, id = "1e0"), session) }
                    waiting.started.await()
                    val note = message(method = "notifications/cancelled", params = """{"requestId":1}""", id = null)
                    client.tell(note, session).status.value shouldBe ACCEPTED
                    waiting.cancelled.await()
                    messagesOf(asked.await()).shouldBeEmpty()
                }
            }
        }

        test("ends with its session") {
            val waiting = Waiting()
            serve(waitingCatalog(waiting)) { client ->
                val session = client.begin()
                client.firstEvent(session)
                waiting.started.await()
                client.end(session) shouldBe NO_CONTENT
                waiting.cancelled.await()
            }
        }
    }

    context("the stream of the server") {
        test("opens within a session, from an event it knows") {
            serve { client ->
                val session = client.begin()
                client.listen(session) shouldBe OK
                client.listen(session, last = "0-0") shouldBe OK
                listOf("9-0", "0-7", "x", "", "1", "0-").forEach { last ->
                    client.listen(session, last) shouldBe BAD_REQUEST
                }
                client.listen("none") shouldBe NOT_FOUND
            }
        }

        test("ends after a while, and the client shows its token anew") {
            serve(
                settings = {
                    security(bearer())
                    sessions { maxListening = 50.milliseconds }
                },
                server = { authorizer(TOKENS, tokens) },
            ) { client ->
                val session = client.begin { by(ADA) }
                repeat(2) { client.opened(session, { by(ADA) }) { stream -> stream.bodyAsText() shouldBe "" } }
            }
        }

        test("ends when the client opens another one") {
            serve { client ->
                val session = client.begin()
                client.opened(session) { older ->
                    client.opened(session) { newer ->
                        older.bodyAsText() shouldBe ""
                        client.end(session) shouldBe NO_CONTENT
                        newer.bodyAsText() shouldBe ""
                    }
                }
            }
        }
    }

    context("an endpoint without sessions") {
        test("answers one message at a time in the older versions") {
            serve(settings = { handshakes = HandshakeMode.Stateless }) { client ->
                val begun = client.tell(handshake)
                begun.headers[SESSION] shouldBe null
                resultOf(begun).text(SPOKEN) shouldBe HANDSHAKE
                resultOf(client.tell(message(LIST))).containsKey("tools") shouldBe true
                val called = client.tell(message(method = CALL, params = ECHOING))
                called.bodyAsText() shouldContain "hi"
                client.tell(message(LIST)) { header(key = VERSION, value = "1") }.status.value shouldBe BAD_REQUEST
                client.tell(message(INITIALIZED, id = null)).status.value shouldBe ACCEPTED
                client.end("any") shouldBe METHOD_NOT_ALLOWED
                client.listen("any") shouldBe METHOD_NOT_ALLOWED
            }
        }

        test("may refuse them and says what it speaks") {
            serve(settings = { handshakes = HandshakeMode.Refused }) { client ->
                listOf(handshake, message(LIST)).forEach { asked ->
                    val response = client.tell(asked)
                    response.status.value shouldBe BAD_REQUEST
                    val data = answerOf(response).within("error", "data")
                    data.getValue("supported").toString() shouldBe """["2026-07-28"]"""
                }
                val versioned = client.tell(message(LIST)) { header(key = VERSION, value = OLDER) }
                val refused = answerOf(versioned).within("error", "data")
                refused.text("requested") shouldBe OLDER
            }
        }
    }
})

private fun waitingCatalog(waiting: Waiting): Catalog = catalogOf(toolsOf(waiting))

private suspend fun Visitor.opened(
    session: String,
    configure: HttpRequestBuilder.() -> Unit = {},
    block: suspend (HttpResponse) -> Unit,
) {
    val asked = preparedGet {
        accepting()
        header(key = SESSION, value = session)
        configure()
    }
    asked.execute { response -> block(response) }
}

private suspend fun Visitor.firstEvent(session: String): String {
    val asked = preparedPost {
        accepting()
        header(key = "Content-Type", value = "application/json")
        header(key = SESSION, value = session)
        setBody(message(method = CALL, params = WAITING).toString())
    }
    return asked.execute { response ->
        val channel = response.bodyAsChannel()
        var line = channel.readLine()
        while (line != null && !line.startsWith("id: ")) line = channel.readLine()
        line.orEmpty().removePrefix("id: ")
    }
}
