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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.server.local.LocalFailure
import com.davils.kapi.runtime.server.local.LocalReply
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.ReplyBody
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.io.bytestring.ByteString
import kotlinx.io.readByteArray
import kotlin.time.Duration

private const val CONTENT_TYPE: String = "Content-Type"

internal class LocalContent(private val codecs: Codecs) {
    suspend fun collected(reply: Reply, maxBytes: Int): Outcome<LocalReply, LocalFailure> =
        when (val body = reply.body) {
            ReplyBody.Empty -> {
                Outcome.Success(LocalReply(reply.status, reply.headers))
            }

            is ReplyBody.Bytes -> {
                sized(reply = reply, mediaType = body.mediaType, content = body.content, maxBytes = maxBytes)
            }

            is ReplyBody.Value -> {
                sized(reply = reply, mediaType = body.mediaType, content = body.encode(codecs), maxBytes = maxBytes)
            }

            is ReplyBody.Stream -> {
                val content = attempted { contentOf(body, maxBytes) }
                content.fold(
                    onSuccess = { bytes ->
                        sized(
                            reply = reply,
                            mediaType = body.mediaType,
                            content = bytes,
                            maxBytes = maxBytes,
                        )
                    },
                    onFailure = { Outcome.Failure(LocalFailure.Broken) },
                )
            }
        }

    private fun sized(
        reply: Reply,
        mediaType: MediaType,
        content: ByteString,
        maxBytes: Int,
    ): Outcome<LocalReply, LocalFailure> {
        if (content.size > maxBytes) return Outcome.Failure(LocalFailure.TooLarge)
        val headers = reply.headers + (CONTENT_TYPE to mediaType.toString())
        return Outcome.Success(LocalReply(status = reply.status, headers = headers, content = content))
    }

    private suspend fun contentOf(body: ReplyBody.Stream, maxBytes: Int): ByteString = coroutineScope {
        val channel = ByteChannel()
        val writer = launch {
            body.write(ReplySink(channel, codecs, Duration.INFINITE))
            channel.flushAndClose()
        }
        val content = channel.readBuffer(maxBytes + 1L).readByteArray()
        val cause = channel.closedCause
        writer.cancel()
        if (cause != null) throw cause
        ByteString(content)
    }
}
