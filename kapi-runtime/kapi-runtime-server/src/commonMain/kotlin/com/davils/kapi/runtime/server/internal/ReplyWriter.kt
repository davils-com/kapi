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

package com.davils.kapi.runtime.server.internal

import com.davils.kapi.runtime.core.codec.Codecs
import com.davils.kapi.runtime.core.negotiation.MediaType
import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.ReplyBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.OutgoingContent
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import io.ktor.utils.io.ByteWriteChannel
import kotlin.time.Duration

internal class ReplyWriter(private val codecs: Codecs, private val heartbeat: Duration = Duration.INFINITE) {
    fun encoded(reply: Reply): Reply {
        val body = reply.body as? ReplyBody.Value ?: return reply
        return Reply(reply.status, reply.headers, ReplyBody.Bytes(body.mediaType, body.encode(codecs)))
    }

    suspend fun write(call: ApplicationCall, reply: Reply) {
        reply.headers.forEach { [name, value] -> call.response.headers.append(name, value, safeOnly = false) }
        val status = HttpStatusCode.fromValue(reply.status)
        val isEmpty = reply.status == HttpStatus.NO_CONTENT || reply.status == HttpStatus.NOT_MODIFIED
        val content = contentOf(status, reply.body.takeUnless { isEmpty } ?: ReplyBody.Empty)
        val isHead = call.request.local.method == HttpMethod.Head
        call.respond(content.takeUnless { isHead } ?: Bodiless(status, content.contentType, content.contentLength))
    }

    private fun contentOf(status: HttpStatusCode, body: ReplyBody): OutgoingContent = when (body) {
        ReplyBody.Empty -> Bodiless(status)
        is ReplyBody.Bytes -> ByteArrayContent(body.content.toByteArray(), contentTypeOf(body.mediaType), status)
        is ReplyBody.Value -> contentOf(status, ReplyBody.Bytes(body.mediaType, body.encode(codecs)))
        is ReplyBody.Stream -> Streamed(status, body, sinkOf = { channel -> ReplySink(channel, codecs, heartbeat) })
    }

    private class Bodiless(
        override val status: HttpStatusCode,
        override val contentType: ContentType? = null,
        override val contentLength: Long? = null,
    ) : OutgoingContent.NoContent()

    private class Streamed(
        override val status: HttpStatusCode,
        private val body: ReplyBody.Stream,
        private val sinkOf: (ByteWriteChannel) -> ReplySink,
    ) : OutgoingContent.WriteChannelContent() {
        override val contentType: ContentType = contentTypeOf(body.mediaType)

        override val contentLength: Long? = body.length

        override suspend fun writeTo(channel: ByteWriteChannel) {
            body.write(sinkOf(channel))
        }
    }

    private companion object {
        fun contentTypeOf(mediaType: MediaType): ContentType = ContentType.parse(mediaType.toString())
    }
}
