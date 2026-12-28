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

import com.davils.kapi.runtime.server.ApiServer
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.ReplyBody
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.principal.Principal
import com.davils.kore.core.principal.withPrincipal
import kotlin.time.Duration

private const val LARGE: Int = 65_536

internal class ReplyStreams(
    private val server: ApiServer,
    private val operation: String,
    private val maxIdle: Duration,
) {
    fun guarded(reply: Reply, principal: Principal?, ticket: Ticket): Reply {
        val stream = streamOf(reply.body) ?: return reply
        val watch = StreamWatch(ticket.departure, maxIdle)
        val body = ReplyBody.Stream(stream.mediaType, stream.length) { sink ->
            val written = attempted { watch.watching(sink) { produced(stream, sink, principal) } }
            written.exceptionOrNull()?.let { failure -> broken(sink, failure, ticket) }
        }
        return Reply(status = reply.status, headers = reply.headers, body = body)
    }

    private fun streamOf(body: ReplyBody): ReplyBody.Stream? {
        val large = (body as? ReplyBody.Bytes)?.takeIf { bytes -> bytes.content.size > LARGE }
        val stream = body as? ReplyBody.Stream
        return stream ?: large?.run {
            ReplyBody.Stream(mediaType, content.size.toLong()) { sink -> sink.write(content) }
        }
    }

    private suspend fun produced(stream: ReplyBody.Stream, sink: ReplySink, principal: Principal?) {
        if (principal == null) return stream.write(sink)
        withPrincipal(principal) { stream.write(sink) }
    }

    private suspend fun broken(sink: ReplySink, failure: Throwable, ticket: Ticket) {
        val end = (failure as? StreamEndedException)?.end ?: StreamEnd.Left.takeIf { sink.isBroken }
        when (end) {
            StreamEnd.Left -> server.context.log.left(operation)
            StreamEnd.Idle -> server.context.log.idled(operation)
            null -> failed(failure)
        }
        ticket.release()
        ticket.departure.enforced()
        sink.fail(failure)
    }

    private fun failed(failure: Throwable) {
        server.telemetry.failed(operation, failure)
        server.context.log.failed(operation, failure)
    }
}
