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

package com.davils.kapi.runtime.client.internal

import com.davils.kapi.runtime.client.call.CallFailure
import com.davils.kapi.runtime.client.channel.ChannelSettings
import com.davils.kapi.runtime.client.channel.channelSettings
import com.davils.kapi.runtime.client.channel.fixture.UnframedEngine
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.websocket.WebSocketException
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.websocket.ChannelConfig
import io.ktor.websocket.ChannelOverflow
import io.ktor.websocket.WebSocketChannelsConfig
import kotlinx.io.IOException

private const val FRAME: Long = 1_024

private val settings: ChannelSettings = channelSettings()

private fun <T> withPlugin(
    configure: WebSockets.Config.() -> Unit = {},
    incoming: WebSocketChannelsConfig.() -> ChannelConfig = { bounded(1) },
    isBrowser: Boolean = true,
    block: (SocketPlugin) -> T,
): T {
    val http = HttpClient(UnframedEngine(MockEngine { respond("") })) {
        install(WebSockets) {
            configure()
            channels {
                this.incoming = incoming()
                outgoing = bounded(1)
            }
        }
    }
    return http.use { client -> block(SocketPlugin(client, isBrowser)) }
}

class SocketPluginTest : FunSpec({
    test("refuses in a browser what a browser cannot do, and nothing of it elsewhere") {
        val limited: WebSockets.Config.() -> Unit = { maxFrameSize = FRAME }
        val dropping: WebSocketChannelsConfig.() -> ChannelConfig = { bounded(1, ChannelOverflow.CLOSE) }

        withPlugin(configure = limited) { plugin -> plugin.refusal(settings) } shouldBe
            CallFailure.ChannelSettingRefused("maxFrameSize")
        withPlugin { plugin -> plugin.refusal(settings) } shouldBe
            CallFailure.ChannelSettingRefused("channels.incoming")
        withPlugin(incoming = dropping) { plugin -> plugin.refusal(settings) } shouldBe null
        withPlugin(configure = limited, isBrowser = false) { plugin -> plugin.refusal(settings) } shouldBe null
        withPlugin(isBrowser = false) { plugin -> plugin.refusal(settings) } shouldBe null
    }

    test("blames the frame limit for a socket that refuses it, and the connection for anything else") {
        val refused = WebSocketException("Max frame size switch is not supported")
        val limited: WebSockets.Config.() -> Unit = { maxFrameSize = FRAME }

        withPlugin(configure = limited) { plugin -> plugin.refusalOf(refused) } shouldBe
            CallFailure.ChannelSettingRefused("maxFrameSize")
        withPlugin(configure = limited) { plugin -> plugin.refusalOf(IOException("down")) } shouldBe
            CallFailure.Unreachable("IOException")
        withPlugin { plugin -> plugin.refusalOf(refused) } shouldBe CallFailure.Unreachable("WebSocketException")
    }
})
