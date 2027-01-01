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

package com.davils.kapi.mcp.protocol.server.fixture

import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.server.Conversation
import com.davils.kapi.mcp.protocol.server.Introduction
import com.davils.kapi.mcp.protocol.server.Service
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal const val HANDSHAKE: String = "2025-11-25"

private const val INITIALIZE: String =
    """{"protocolVersion":"$HANDSHAKE","capabilities":{"elicitation":{"form":{}},"sampling":{},"roots":{}},""" +
        """"clientInfo":{"name":"probe","version":"1","title":"Probe"}}"""

private const val META: String =
    """{"_meta":{"io.modelcontextprotocol/protocolVersion":"2026-07-28",""" +
        """"io.modelcontextprotocol/clientCapabilities":{"roots":{}},""" +
        """"io.modelcontextprotocol/clientInfo":{"name":"modern","version":"2"}}}"""

private val LONGEST: Duration = 10.seconds

internal val notes: Introduction = Introduction(
    server = Party(name = "notes", version = "1.0"),
    capabilities = objectOf("""{"tools":{}}"""),
    instructions = "Be brief.",
    timeToLive = 5.seconds,
    isShared = true,
)

internal fun objectOf(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

internal fun Outcome<JsonObject, ProtocolFailure>.value(): JsonObject =
    shouldBeInstanceOf<Outcome.Success<JsonObject>>().value

internal fun Outcome<JsonObject, ProtocolFailure>.failure(): ProtocolFailure =
    shouldBeInstanceOf<Outcome.Failure<ProtocolFailure>>().failure

internal class Talk(introduction: Introduction, service: Service) {
    private val sent: Channel<Sent> = Channel(Channel.UNLIMITED)

    val conversation: Conversation = Conversation(
        introduction = introduction,
        service = service,
        outlet = { message, relatedTo -> sent.send(Sent(message, relatedTo)) },
    )

    suspend fun next(): Sent = withTimeout(LONGEST) { sent.receive() }

    suspend fun ask(method: String, params: JsonObject = JsonObject(emptyMap()), id: Int = 1) {
        conversation.receive(Message.Request(JsonPrimitive(id), method, params))
    }

    suspend fun askStateless(method: String, id: Int = 1) {
        ask(method, objectOf(META), id)
    }

    suspend fun answer(): Message.Answer = next().message.shouldBeInstanceOf<Message.Answer>()

    suspend fun lastAnswer(): Message.Answer {
        var message = next().message
        while (message !is Message.Answer) message = next().message
        return message
    }

    suspend fun greet() {
        ask(method = "initialize", params = objectOf(INITIALIZE), id = 0)
        answer().outcome.value()
        conversation.receive(Message.Notification("notifications/initialized", JsonObject(emptyMap())))
    }

    fun isQuiet(): Boolean = sent.tryReceive().isFailure

    data class Sent(val message: Message, val relatedTo: JsonPrimitive?)
}

internal suspend fun talking(introduction: Introduction = notes, service: Service, block: suspend Talk.() -> Unit) {
    val talk = Talk(introduction, service)
    talk.conversation.open()
    talk.block()
    talk.conversation.close()
}
