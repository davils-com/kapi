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
import com.davils.kapi.runtime.server.operation.Operation
import io.ktor.server.application.ApplicationCall

internal class Exchange(server: ApiServer, private val operation: Operation) {
    private val context = server.contextOf(operation)
    private val reader = RequestReader(
        context = context,
        settings = server.settings,
        credentialHeaders = CredentialHeaders.of(operation.security),
    )
    private val writer = ReplyWriter(context.codecs, server.settings.heartbeat)
    private val runner = OperationRunner(server, operation)

    val broken: QueryAnswer = QueryAnswer(refuses = reader::refuses, serve = ::serve)

    suspend fun serve(call: ApplicationCall) {
        val ticket = Ticket(Departure.of(call))
        try {
            val reply = runner.run(HttpArrival(call, operation, reader), ticket)
            writer.write(call, reply)
            ticket.complete(reply.status)
        } finally {
            ticket.leave()
        }
    }
}
