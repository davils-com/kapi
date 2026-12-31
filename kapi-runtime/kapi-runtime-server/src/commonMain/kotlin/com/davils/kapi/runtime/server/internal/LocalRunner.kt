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

import com.davils.kapi.runtime.core.response.headersOf
import com.davils.kapi.runtime.server.ApiServer
import com.davils.kapi.runtime.server.local.LocalFailure
import com.davils.kapi.runtime.server.local.LocalOrigin
import com.davils.kapi.runtime.server.local.LocalReply
import com.davils.kapi.runtime.server.local.LocalRequest
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.request.Peer
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.currentCoroutineContext

private const val HTTPS: String = "https"

private const val LOCALHOST: String = "localhost"

internal class LocalRunner(
    server: ApiServer,
    private val operation: Operation,
    schemes: Map<String, String>,
) {
    private val context: ServerContext = server.contextOf(operation)
    private val sensitiveHeaders: Set<String> = server.settings.sensitiveHeaders
    private val assembler: RequestAssembler = RequestAssembler(context)
    private val content: LocalContent = LocalContent(context.codecs)
    private val runner: OperationRunner =
        OperationRunner(server, operation, LocalAccess(server.gate, operation.security, schemes))

    fun takes(request: LocalRequest): Boolean = operation.method == request.method

    suspend fun serve(request: LocalRequest, maxBytes: Int): Outcome<LocalReply, LocalFailure> {
        val origin = currentCoroutineContext()[LocalOrigin] as? LocalOrigin.Arrived
        val ticket = Ticket()
        try {
            val reply = runner.run(arrivalOf(request, sourceOf(origin)), ticket)
            val collected = content.collected(reply, maxBytes)
            ticket.complete(reply.status)
            return collected
        } finally {
            ticket.leave()
        }
    }

    private fun sourceOf(origin: LocalOrigin.Arrived?): Source {
        if (origin == null) return Source()
        val caller = origin.request
        return Source(peer = caller.peer, scheme = caller.scheme, authority = caller.authority)
    }

    private fun arrivalOf(request: LocalRequest, source: Source): LocalArrival {
        val entries = request.headers.groupBy(
            keySelector = { [name, _] -> name },
            valueTransform = { [_, value] -> value },
        )
        val headers = headersOf(entries, sensitiveHeaders)
        val read = assembler.read(
            line = RequestLine(
                operation = operation.name,
                method = operation.method,
                scheme = source.scheme,
                authority = source.authority,
                path = request.path,
                rawQuery = request.rawQuery,
            ),
            path = operation.route.valuesOf(request.path),
            headers = headers,
            peer = source.peer,
            body = BodySource.buffered(request.body, context.limits),
        )
        return LocalArrival(fields = headers, peer = source.peer, request = read)
    }

    private data class Source(
        val peer: Peer = Peer(),
        val scheme: String = HTTPS,
        val authority: String = LOCALHOST,
    )
}
