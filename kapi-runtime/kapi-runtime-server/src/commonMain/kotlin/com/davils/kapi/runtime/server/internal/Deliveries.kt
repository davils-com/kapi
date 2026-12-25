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

import com.davils.kapi.runtime.core.response.HttpStatus
import com.davils.kapi.runtime.server.ApiServer
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kapi.runtime.server.webhook.DeliveryVerifier
import com.davils.kapi.runtime.server.webhook.Verdict
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

private const val FIRST_SERVER_ERROR: Int = 500

internal class Deliveries(
    private val server: ApiServer,
    private val operation: Operation,
    private val outages: Outages,
) {
    private val context = server.context

    private val challenges = Challenges(server.settings.realm)

    private val verifier: DeliveryVerifier? = server.settings.verifier

    suspend fun verify(request: Request, next: suspend (Request) -> Reply): Reply {
        if (verifier == null && operation.security.isEmpty()) return unverified()
        val wait = verifier?.let { server.attempts?.waitOf(request) }
        return wait?.let(::locked) ?: read(request, next)
    }

    private suspend fun read(request: Request, next: suspend (Request) -> Reply): Reply =
        when (val read = request.body.bytes(context.limits.maxRequestBytes)) {
            is BodyRead.Refused -> unread(read.refusal.status, read.refusal.code)
            is BodyRead.Read -> checked(request.buffered(read.value), read.value, next)
        }

    private suspend fun checked(request: Request, content: ByteString, next: suspend (Request) -> Reply): Reply {
        val outcome = attempted { verifier?.verify(request, content) ?: Verdict.Accepted }
        if (outcome.getOrNull() == Verdict.Accepted) return processed(request, next)
        withContext(NonCancellable) { request.state.release() }
        return outcome.fold(onSuccess = { refused(request) }, onFailure = ::failed)
    }

    private suspend fun processed(request: Request, next: suspend (Request) -> Reply): Reply {
        var isProcessed = false
        try {
            val reply = next(request)
            val isAnswered = reply.status < FIRST_SERVER_ERROR && reply.status != HttpStatus.TOO_MANY_REQUESTS
            isProcessed = isAnswered && request.state.isHandled
            return reply
        } finally {
            if (!isProcessed) withContext(NonCancellable) { request.state.release() }
        }
    }

    private fun refused(request: Request): Reply {
        server.attempts?.count(request)
        return unverified()
    }

    private fun failed(failure: Throwable): Reply {
        outages.reported(failure)
        return outages.reply()
    }

    private fun locked(wait: Duration): Reply {
        context.log.locked(operation.name)
        return context.problems.limited(ProblemReplies.secondsOf(wait))
    }

    private fun unread(status: Int, code: String): Reply {
        context.log.invalid(operation = operation.name, status = status, code = code, violations = 0)
        return context.problems.problem(status, code)
    }

    private fun unverified(): Reply {
        context.log.unauthenticated(operation.name, isForbidden = false)
        return context.problems.unverified(challenges.unverified())
    }
}
