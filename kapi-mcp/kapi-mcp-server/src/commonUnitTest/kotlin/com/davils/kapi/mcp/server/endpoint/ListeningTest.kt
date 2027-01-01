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

import com.davils.kapi.mcp.core.Contribution
import com.davils.kapi.mcp.core.contribution
import com.davils.kapi.mcp.core.reply.PromptResult
import com.davils.kapi.mcp.core.reply.ToolResult
import com.davils.kapi.mcp.server.ServerProfile
import com.davils.kapi.mcp.server.SubscriptionSettingsBuilder
import com.davils.kapi.mcp.server.fixture.ADA
import com.davils.kapi.mcp.server.fixture.Board
import com.davils.kapi.mcp.server.fixture.INVALID_PARAMS
import com.davils.kapi.mcp.server.fixture.NOTE
import com.davils.kapi.mcp.server.fixture.Session
import com.davils.kapi.mcp.server.fixture.Session.Companion.heardIn
import com.davils.kapi.mcp.server.fixture.TOKENS
import com.davils.kapi.mcp.server.fixture.Visitor
import com.davils.kapi.mcp.server.fixture.bearer
import com.davils.kapi.mcp.server.fixture.by
import com.davils.kapi.mcp.server.fixture.catalogOf
import com.davils.kapi.mcp.server.fixture.code
import com.davils.kapi.mcp.server.fixture.describing
import com.davils.kapi.mcp.server.fixture.handshake
import com.davils.kapi.mcp.server.fixture.member
import com.davils.kapi.mcp.server.fixture.mounted
import com.davils.kapi.mcp.server.fixture.objectOf
import com.davils.kapi.mcp.server.fixture.profile
import com.davils.kapi.mcp.server.fixture.resultOf
import com.davils.kapi.mcp.server.fixture.sending
import com.davils.kapi.mcp.server.fixture.serve
import com.davils.kapi.mcp.server.fixture.stateless
import com.davils.kapi.mcp.server.fixture.text
import com.davils.kapi.mcp.server.fixture.tokens
import com.davils.kapi.mcp.server.fixture.toolsOf
import com.davils.kapi.mcp.server.fixture.within
import com.davils.kapi.mcp.server.serverProfile
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val LISTEN: String = "subscriptions/listen"

private const val SUBSCRIBE: String = "resources/subscribe"

private const val UNSUBSCRIBE: String = "resources/unsubscribe"

private const val META: String = "_meta"

private const val RESULT: String = "result"

private const val METHOD: String = "method"

private const val PARAMS: String = "params"

private const val TOOLS_CHANGED: String = "notifications/tools/list_changed"

private const val UPDATED: String = "notifications/resources/updated"

private const val MARK: String = "io.modelcontextprotocol/subscriptionId"

private const val INTERNAL: Int = -32_603

private const val METHOD_NOT_FOUND: Int = -32_601

private const val CHANGING: String = """"tools":{"listChanged":true}"""

private val id: JsonPrimitive = JsonPrimitive(7)

private val discovering: JsonObject = stateless("server/discover")

private val told: ServerProfile = profileOf { interval = Duration.ZERO }

private fun profileOf(block: SubscriptionSettingsBuilder.() -> Unit): ServerProfile =
    serverProfile(name = "notes", version = "1") { subscriptions(block) }

private fun toolIn(namespace: String): Contribution =
    contribution(namespace) { tool("new") { handle { ToolResult.text("done") } } }

private fun promptIn(namespace: String): Contribution =
    contribution(namespace) { prompt("new") { render { PromptResult(emptyList()) } } }

private fun listening(notifications: String): JsonObject {
    val message = stateless(method = LISTEN, params = """{"notifications":$notifications}""")
    return JsonObject(message + ("id" to id))
}

private suspend fun Visitor.listen(
    notifications: String,
    configure: HttpRequestBuilder.() -> Unit = {},
    block: suspend (ByteReadChannel) -> Unit,
) {
    val message = listening(notifications)
    val call = preparedPost {
        sending(message.toString())
        describing(message)
        configure()
    }
    call.execute { response -> block(response.bodyAsChannel()) }
}

private suspend fun Session.subscribed(uri: String): JsonObject = ask(method = SUBSCRIBE, params = """{"uri":"$uri"}""")

private suspend fun Session.unsubscribed(uri: String): JsonObject =
    ask(method = UNSUBSCRIBE, params = """{"uri":"$uri"}""")

class ListeningTest : FunSpec({
    context("a client that listens") {
        test("learns first what it is told about, and then what changes") {
            val board = Board()
            val catalog = catalogOf(toolsOf(), board.contribution)
            serve(catalog, profile = told) { client ->
                val resources = """["${board.uri}","$NOTE","note://no"]"""
                val wanted = """{"toolsListChanged":true,"resourceSubscriptions":$resources}"""
                client.listen(wanted) { lines ->
                    val begun = heardIn(lines)
                    begun.text(METHOD) shouldBe "notifications/subscriptions/acknowledged"
                    begun.within(PARAMS, "notifications") shouldBe
                        objectOf("""{"toolsListChanged":true,"resourceSubscriptions":["${board.uri}"]}""")
                    begun.within(PARAMS, META)[MARK] shouldBe id

                    val _ = catalog.add(promptIn("p"))
                    val _ = catalog.add(toolIn("n"))
                    val changed = heardIn(lines)
                    changed.text(METHOD) shouldBe TOOLS_CHANGED
                    changed.within(PARAMS, META)[MARK] shouldBe id

                    board.change()
                    val updated = heardIn(lines)
                    updated.text(METHOD) shouldBe UPDATED
                    updated.member(PARAMS).text("uri") shouldBe board.uri
                    updated.within(PARAMS, META)[MARK] shouldBe id
                }
            }
        }

        test("learns of a resource that went and came back") {
            val board = Board()
            val catalog = catalogOf(board.contribution)
            serve(catalog, profile = told) { client ->
                client.listen("""{"resourceSubscriptions":["${board.uri}"]}""") { lines ->
                    val _ = heardIn(lines)
                    board.change()
                    heardIn(lines).text(METHOD) shouldBe UPDATED
                    catalog.remove(setOf("b"))
                    board.isLeft()
                    val _ = catalog.add(board.contribution)
                    heardIn(lines).text(METHOD) shouldBe UPDATED
                }
            }
        }

        test("gets an answer when the server ends, and one at once afterwards") {
            val served = endpoint(catalogOf(), profile)
            mounted(served) { client ->
                client.listen("""{"promptsListChanged":true}""") { lines ->
                    val _ = heardIn(lines)
                    served.close()
                    val result = heardIn(lines).member(RESULT)
                    result.text("resultType") shouldBe "complete"
                    result.member(META)[MARK] shouldBe id
                }
                client.listen("{}") { lines ->
                    val _ = heardIn(lines)
                    heardIn(lines).containsKey(RESULT) shouldBe true
                }
            }
        }

        test("asks again after a while, unless nobody knows who it is") {
            val brief = profileOf { maxListening = 50.milliseconds }
            serve(
                catalog = catalogOf(),
                profile = brief,
                settings = { security(bearer()) },
                server = { authorizer(TOKENS, tokens) },
            ) { client ->
                client.listen("{}", configure = { by(ADA) }) { lines ->
                    val _ = heardIn(lines)
                    heardIn(lines).containsKey(RESULT) shouldBe true
                }
            }
            val catalog = catalogOf()
            serve(catalog, profile = brief) { client ->
                client.listen("""{"toolsListChanged":true}""") { lines ->
                    val _ = heardIn(lines)
                    delay(100.milliseconds)
                    val _ = catalog.add(toolIn("late"))
                    heardIn(lines).text(METHOD) shouldBe TOOLS_CHANGED
                }
            }
        }

        test("shares the places and the resources it may name with others") {
            val boards = listOf(Board("a"), Board("b"))
            val uris = boards.joinToString { board -> "\"${board.uri}\"" }
            val catalog = catalogOf(boards.first().contribution, boards.last().contribution)
            val narrow = profileOf {
                maxListeners = 1
                maxResources = 1
            }
            serve(catalog, profile = narrow) { client ->
                client.listen("""{"resourceSubscriptions":[$uris]}""") { lines ->
                    val agreed = heardIn(lines).within(PARAMS, "notifications")
                    agreed shouldBe objectOf("""{"resourceSubscriptions":["${boards.first().uri}"]}""")
                    client.answered(listening("{}")).code() shouldBe INTERNAL
                }
            }
        }

        test("says what it wants") {
            serve { client -> client.answered(listening("1")).code() shouldBe INVALID_PARAMS }
        }
    }

    context("a client with a session") {
        test("is told in the stream of the server") {
            val board = Board()
            val catalog = catalogOf(board.contribution)
            serve(catalog, profile = told) { client ->
                val session = Session.begin(client)
                val subject = """{"uri":"${board.uri}"}"""
                repeat(times = 2) { session.subscribed(board.uri).member(RESULT) shouldBe objectOf("{}") }
                session.listen { lines ->
                    board.change()
                    heardIn(lines).toString() shouldBe """{"jsonrpc":"2.0","method":"$UPDATED","params":$subject}"""
                    session.unsubscribed(board.uri).member(RESULT) shouldBe objectOf("{}")
                    board.isLeft()
                    val _ = catalog.add(toolIn("n"))
                    heardIn(lines).text(METHOD) shouldBe TOOLS_CHANGED
                }
            }
        }

        test("subscribes only to what tells of its changes, and to so many") {
            val boards = listOf(Board("a"), Board("b"))
            val catalog = catalogOf(toolsOf(), boards.first().contribution, boards.last().contribution)
            serve(catalog, profile = profileOf { maxResources = 1 }) { client ->
                val session = Session.begin(client)
                session.subscribed(NOTE).code() shouldBe INVALID_PARAMS
                session.ask(SUBSCRIBE).code() shouldBe INVALID_PARAMS
                session.ask(UNSUBSCRIBE).code() shouldBe INVALID_PARAMS
                session.subscribed(boards.first().uri).containsKey(RESULT) shouldBe true
                session.subscribed(boards.last().uri).code() shouldBe INTERNAL
            }
        }
    }

    context("a server") {
        test("says that it tells of changes, where it does") {
            serve { client ->
                client.result(discovering).toString() shouldContain CHANGING
                resultOf(client.tell(handshake)).toString() shouldContain CHANGING
            }
            serve(settings = { handshakes = HandshakeMode.Stateless }) { client ->
                client.result(discovering).toString() shouldContain CHANGING
                resultOf(client.tell(handshake)).toString() shouldNotContain CHANGING
            }
        }

        test("that tells of none knows no way to ask for it") {
            serve(profile = profileOf { isEnabled = false }) { client ->
                client.result(discovering).toString() shouldNotContain CHANGING
                client.answered(listening("{}")).code() shouldBe METHOD_NOT_FOUND
                val session = Session.begin(client)
                session.subscribed(NOTE).code() shouldBe METHOD_NOT_FOUND
            }
        }
    }
})
