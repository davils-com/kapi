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

package com.davils.kapi.mcp.protocol.client.fixture

import com.davils.kapi.mcp.protocol.client.ClientProfile
import com.davils.kapi.mcp.protocol.client.Conversation
import com.davils.kapi.mcp.protocol.client.Desk
import com.davils.kapi.mcp.protocol.client.NegotiationMode
import com.davils.kapi.mcp.protocol.client.Outlet
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal const val DISCOVERED: String =
    """{"resultType":"complete","supportedVersions":["2026-07-28"],"capabilities":{"tools":{}},""" +
        """"instructions":"Be brief.","ttlMs":0,"cacheScope":"private",""" +
        """"_meta":{"io.modelcontextprotocol/serverInfo":{"name":"notes","version":"2"}}}"""

internal const val GREETED: String =
    """{"protocolVersion":"2025-06-18","capabilities":{"tools":{"listChanged":true}},""" +
        """"serverInfo":{"name":"notes","version":"1","title":"Notes"},"instructions":"Be kind."}"""

internal const val ABILITIES: String =
    """{"roots":{"listChanged":true},"elicitation":{"form":{},"url":{}},"extensions":{"a/b":{}}}"""

internal val LONGEST: Duration = 10.seconds

internal fun objectOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

internal fun <T, F> Outcome<T, F>.value(): T = shouldBeInstanceOf<Outcome.Success<T>>().value

internal fun <T, F> Outcome<T, F>.failure(): F = shouldBeInstanceOf<Outcome.Failure<F>>().failure

internal class Peer(
    mode: NegotiationMode = NegotiationMode.Automatic,
    timeout: Duration = LONGEST,
    private val hints: (String?) -> Boolean = { false },
    private val react: suspend Peer.(Message) -> String? = { null },
) : Outlet<String>, Desk {
    val sent: MutableList<Message> = mutableListOf()
    val heard: MutableList<Message.Notification> = mutableListOf()

    val conversation: Conversation<String> = Conversation(
        profile = ClientProfile(
            client = Party(name = "probe", version = "1"),
            capabilities = objectOf(ABILITIES),
            mode = mode,
            probeTimeout = timeout,
            openTimeout = timeout,
            handshakeCapabilities = objectOf("""{"elicitation":{"form":{}}}"""),
        ),
        desk = this,
        outlet = this,
    )

    override suspend fun send(message: Message): String? {
        sent += message
        return react(message)
    }

    override fun isHandshakeLikely(failure: String?): Boolean = hints(failure)

    override suspend fun answer(request: Message.Request): Outcome<JsonObject, ProtocolFailure> {
        check(request.method != "broken") { "never told" }
        val roots = objectOf("""{"roots":[]}""").takeIf { request.method == "roots/list" }
        return roots?.let { found -> Outcome.Success(found) } ?: Outcome.Failure(ProtocolFailure(CODE, "not here"))
    }

    override suspend fun heed(notification: Message.Notification) {
        heard += notification
    }

    suspend fun reply(to: Message, result: String): String? {
        val request = to.shouldBeInstanceOf<Message.Request>()
        conversation.receive(Message.Answer(request.id, Outcome.Success(objectOf(result))))
        return null
    }

    suspend fun refuse(to: Message, failure: ProtocolFailure): String? {
        val request = to.shouldBeInstanceOf<Message.Request>()
        conversation.receive(Message.Answer(request.id, Outcome.Failure(failure)))
        return null
    }

    suspend fun say(method: String, params: String) {
        conversation.receive(Message.Notification(method, objectOf(params)))
    }

    fun methods(): List<String> = sent.map { message ->
        when (message) {
            is Message.Request -> message.method
            is Message.Notification -> message.method
            is Message.Answer -> "answer"
        }
    }

    fun last(): Message.Request = sent.filterIsInstance<Message.Request>().last()

    fun answered(id: Int): Outcome<JsonObject, ProtocolFailure> {
        val answers = sent.filterIsInstance<Message.Answer>()
        return answers.single { answer -> answer.id == JsonPrimitive(id) }.outcome
    }

    companion object {
        const val CODE: Int = -32_050

        fun modern(react: suspend Peer.(Message.Request) -> String? = { null }): Peer = Peer { message ->
            val request = message as? Message.Request
            val isQuestion = request?.method == MethodNames.DISCOVER
            if (isQuestion) reply(message, DISCOVERED)
            request?.takeUnless { isQuestion }?.let { asked -> react(asked) }
        }

        fun older(react: suspend Peer.(Message.Request) -> String? = { null }): Peer = Peer { message ->
            val request = message as? Message.Request
            val opening = setOf(MethodNames.DISCOVER, MethodNames.INITIALIZE)
            if (request?.method == MethodNames.DISCOVER) refuse(message, ProtocolFailure(CODE, "Not initialized"))
            if (request?.method == MethodNames.INITIALIZE) reply(message, GREETED)
            request?.takeUnless { asked -> asked.method in opening }?.let { asked -> react(asked) }
        }
    }
}
