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

import com.davils.kapi.runtime.client.channel.ChannelClose
import com.davils.kapi.runtime.client.channel.ChannelSpec
import com.davils.kapi.runtime.client.channel.CloseKind
import com.davils.kapi.runtime.core.codec.Codec
import com.davils.kapi.runtime.core.codec.Decoding
import com.davils.kore.core.failure.isolated
import io.ktor.websocket.ChannelOverflowException
import io.ktor.websocket.Frame
import io.ktor.websocket.FrameTooBigException
import io.ktor.websocket.FrameType
import io.ktor.websocket.ProtocolViolationException
import io.ktor.websocket.readReason
import kotlinx.io.Buffer
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteArray

private const val THROWN: String = "The codec failed to read the message"

internal class ChannelReader<R : Any>(
    private val opened: OpenedChannel,
    private val spec: ChannelSpec<*, R>,
    private val codec: Codec,
    private val link: ChannelLink,
    private val deliver: suspend (R, ByteString) -> Boolean,
) {
    private val settings = spec.settings

    private val assembled: Buffer = Buffer()

    private var isBroken: Boolean = false

    var close: ChannelClose? = null
        private set

    var isDrained: Boolean = false
        private set

    suspend fun read() {
        val incoming = opened.session.incoming
        var isOpen = true
        while (isOpen) {
            val received = incoming.receiveCatching()
            val frame = received.getOrNull()
            if (frame == null) lost(received.exceptionOrNull())
            isOpen = frame != null && handled(frame)
        }
    }

    private fun lost(cause: Throwable?) {
        isDrained = cause == null
        val broken = CloseKind.TooBig.takeIf { cause is FrameTooBigException }
            ?: CloseKind.ProtocolError.takeIf { cause is ProtocolViolationException }
            ?: CloseKind.PolicyViolation.takeIf { cause is ChannelOverflowException }
        broken?.let(::breach)
        link.end(ChannelClose(code = CloseKind.Abnormal.code), ChannelEnd.Cause.Lost)
    }

    private suspend fun handled(frame: Frame): Boolean {
        link.heard(frame)
        when (frame.frameType) {
            FrameType.TEXT -> data(frame)
            FrameType.BINARY -> data(frame)
            FrameType.CLOSE -> closed(frame)
            FrameType.PING -> Unit
            FrameType.PONG -> Unit
        }
        return close == null
    }

    private fun closed(frame: Frame) {
        val reason = Frame.Close(frame.data).readReason()
        val named = reason?.let { [code, message] -> ChannelClose(code = code.toInt(), reason = message) }
        val found = named ?: ChannelClose(code = CloseKind.NoStatus.code)
        close = found
        link.end(found, ChannelEnd.Cause.Peer)
    }

    private suspend fun data(frame: Frame) {
        if (isBroken) return
        val frameLimit = settings.maxFrameBytes.takeUnless { opened.isManaged } ?: settings.maxMessageBytes
        val isTooBig = frame.data.size > frameLimit || assembled.size + frame.data.size > settings.maxMessageBytes
        if (isTooBig) return breach(CloseKind.TooBig)
        assembled.write(frame.data)
        if (frame.fin) delivered(assembled.readByteArray())
    }

    private suspend fun delivered(bytes: ByteArray) {
        val content = ByteString(bytes)
        val decoding = isolated { codec.decode(spec.receiveDeserializer, content) }
        when (val decoded = decoding.getOrElse { Decoding.Failed(THROWN) }) {
            is Decoding.Decoded -> if (!deliver(decoded.value, content)) breach(CloseKind.PolicyViolation)
            is Decoding.Failed -> breach(CloseKind.InvalidPayload)
        }
    }

    private fun breach(kind: CloseKind) {
        isBroken = true
        link.end(ChannelClose(code = kind.code, isLocal = true), ChannelEnd.Cause.Breach)
    }
}
