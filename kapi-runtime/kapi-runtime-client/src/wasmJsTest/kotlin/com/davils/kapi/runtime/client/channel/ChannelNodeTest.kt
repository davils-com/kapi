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

package com.davils.kapi.runtime.client.channel

import com.davils.kapi.runtime.client.apiClient
import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.call.apiCall
import com.davils.kapi.runtime.client.channel.fixture.Message
import com.davils.kapi.runtime.client.channel.fixture.withEchoServer
import com.davils.kapi.runtime.core.destination.destinationPolicy
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.websocket.ChannelOverflow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList

private const val HTTP: String = "http"

private const val HOST: String = "127.0.0.1"

private const val QUEUE: Int = 16

private const val LIMIT: Long = 64

private fun specOf(configure: ChannelSettingsBuilder.() -> Unit = {}): ChannelSpec<Message, Message> = ChannelSpec(
    sendSerializer = Message.serializer(),
    receiveDeserializer = Message.serializer(),
    settings = channelSettings(configure),
)

private val bounded: WebSockets.Config.() -> Unit = {
    channels {
        incoming = bounded(QUEUE, ChannelOverflow.CLOSE)
        outgoing = bounded(QUEUE)
    }
}

private suspend fun <T> opened(
    sockets: WebSockets.Config.() -> Unit = bounded,
    spec: ChannelSpec<Message, Message> = specOf(),
    block: suspend ChannelSession<Message, Message>.() -> T,
): ChannelOutcome<T> = withEchoServer { port ->
    val http = HttpClient(Js) {
        followRedirects = false
        install(WebSockets, sockets)
    }
    http.use { engine ->
        val client = apiClient(engine) {
            baseUrl = "$HTTP://$HOST:$port"
            destinations = destinationPolicy {
                schemes = setOf(HTTP)
                hosts = setOf(HOST)
            }
        }
        client.channel(apiCall(operation = "chat", method = "GET") { path("/chat") }, spec, block)
    }
}

class ChannelNodeTest : FunSpec({
    context("a channel on the engine of JavaScript") {
        test("opens, exchanges messages and closes normally") {
            val outcome = opened {
                send(Message("hello")) shouldBe true
                incoming.first()
            }

            outcome shouldBe ChannelOutcome.Completed(
                value = Message("hello"),
                close = ChannelClose(code = CloseKind.Normal.code, isLocal = true),
            )
        }

        test("ends with 1009 for a message beyond its limits") {
            val outcome = opened(spec = specOf { maxMessageBytes = LIMIT }) {
                send(Message("x".repeat(LIMIT.toInt())))
                incoming.toList()
            }

            outcome.shouldBeInstanceOf<ChannelOutcome.Completed<List<Message>>>().close shouldBe
                ChannelClose(code = CloseKind.TooBig.code, isLocal = true)
        }

        test("names the setting the engine refuses") {
            val framed = opened(sockets = {
                bounded()
                maxFrameSize = LIMIT
            }) { }
            val suspending = opened(sockets = {
                channels {
                    incoming = bounded(QUEUE)
                    outgoing = bounded(QUEUE)
                }
            }) { }

            framed shouldBe ChannelOutcome.Failed(CallFailure.ChannelSettingRefused("maxFrameSize"))
            suspending shouldBe ChannelOutcome.Failed(CallFailure.ChannelSettingRefused("channels.incoming"))
        }
    }
})
