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
import io.ktor.client.HttpClient
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.plugins.websocket.WebSocketException
import io.ktor.client.plugins.websocket.WebSocketExtensionsCapability
import io.ktor.client.plugins.websocket.WebSockets
import kotlinx.coroutines.channels.Channel

private const val FRAME_SETTING: String = "maxFrameSize"

private const val INCOMING_SETTING: String = "channels.incoming"

internal class SocketPlugin(http: HttpClient, private val isBrowser: Boolean = isBrowserEngine(http.engine)) {
    private val plugin: WebSockets? = http.pluginOrNull(WebSockets)

    private val isFrameLimited: Boolean = plugin != null && plugin.maxFrameSize != Int.MAX_VALUE.toLong()

    val isFramed: Boolean = WebSocketExtensionsCapability in http.engine.supportedCapabilities

    fun refusal(settings: ChannelSettings): CallFailure? {
        val installed = plugin ?: return CallFailure.ChannelsNotInstalled
        val queues = listOf(installed.channelsConfig.incoming, installed.channelsConfig.outgoing)
        val isUnframed = isFramed && installed.maxFrameSize > settings.maxFrameBytes
        val isUnbounded = queues.any { queue -> queue.capacity == Channel.UNLIMITED }
        return CallFailure.ChannelFramesUnbounded(installed.maxFrameSize).takeIf { isUnframed }
            ?: CallFailure.ChannelQueuesUnbounded.takeIf { isUnbounded }
            ?: CallFailure.ChannelSettingRefused(FRAME_SETTING).takeIf { isBrowser && isFrameLimited }
            ?: CallFailure.ChannelSettingRefused(INCOMING_SETTING).takeIf { isBrowser && queues.first().canSuspend }
    }

    fun refusalOf(failure: Throwable): CallFailure {
        val isRefused = failure is WebSocketException && isFrameLimited
        val refused = CallFailure.ChannelSettingRefused(FRAME_SETTING).takeIf { isRefused }
        return refused ?: CallFailure.Unreachable(failure::class.simpleName.orEmpty())
    }
}
