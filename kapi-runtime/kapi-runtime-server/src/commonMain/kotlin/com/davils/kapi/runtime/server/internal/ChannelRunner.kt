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
import com.davils.kapi.runtime.server.channel.ChannelEndpoint
import com.davils.kapi.runtime.server.channel.ChannelSession
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.principal.withPrincipal
import io.ktor.server.application.ApplicationCall
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.util.AttributeKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val UPGRADE: String = "upgrade"

private const val WEBSOCKET: String = "websocket"

private const val RETRY_AFTER: String = "3"

private const val TRY_AGAIN_LATER: Short = 1013

internal class ChannelRunner<Receive : Any, Send : Any>(
    private val server: ApiServer,
    private val endpoint: ChannelEndpoint<Receive, Send>,
) {
    private val context = server.context

    private val telemetry = server.telemetry

    private val reader = RequestReader(
        context = context,
        settings = server.settings,
        credentialHeaders = CredentialHeaders.of(endpoint.security),
    )

    private val origins = OriginCheck(server.settings.allowedOrigins, endpoint.security)

    private val outages = Outages(server, endpoint.name)

    private val writer = ReplyWriter(context.codecs)

    val broken: QueryAnswer = QueryAnswer(refuses = reader::refuses, serve = ::admit)

    private val slots = ChannelSlots(endpoint.limits.maxSessions)

    suspend fun admit(call: ApplicationCall) {
        val reply = when (val read = reader.read(call = call, operation = endpoint.name, route = endpoint.route)) {
            is RequestRead.Refused -> refused(read)
            is RequestRead.Read -> admitted(call, read.request)
        }
        reply?.let { found -> writer.write(call, found) }
    }

    suspend fun refuseProtocol(call: ApplicationCall) {
        val reply = context.problems.problem(HttpStatus.BAD_REQUEST, ServerCodes.UPGRADE_REQUIRED)
        writer.write(call, refused(RequestRead.Refused(reply, ServerCodes.UPGRADE_REQUIRED)))
    }

    suspend fun run(session: DefaultWebSocketServerSession, protocol: String?) {
        val request = session.call.attributes[REQUEST]
        val limits = endpoint.limits
        session.maxFrameSize = maxOf(a = limits.maxFrameBytes, b = limits.maxMessageBytes).toLong()
        session.pingIntervalMillis = limits.pingInterval.inWholeMilliseconds
        session.timeoutMillis = limits.timeout.inWholeMilliseconds
        val typed = TypedSession(
            session = session,
            request = request,
            protocol = protocol,
            endpoint = endpoint,
            codecs = context.codecs,
        )
        slots.within(refused = { refused(typed) }) { served(typed, request) }
        if (typed.isCut) throw CancellationException("The client of the channel took or answered nothing")
    }

    private suspend fun refused(session: TypedSession<Receive, Send>) {
        context.log.overloaded(endpoint.name)
        session.finish(TRY_AGAIN_LATER)
    }

    private suspend fun served(session: TypedSession<Receive, Send>, request: Request) {
        val started = telemetry.timeSource.markNow()
        telemetry.opened(channel = endpoint.name, protocol = session.protocol)
        try {
            val failure = supervised(session) { attempted { handle(session, request) }.exceptionOrNull() }
            failure?.let { found -> reported(found) }
            session.finish(ChannelSession.INTERNAL_ERROR.takeIf { failure != null } ?: ChannelSession.NORMAL)
        } finally {
            telemetry.closed(channel = endpoint.name, code = session.closeCode, duration = started.elapsedNow())
        }
    }

    private suspend fun supervised(
        session: TypedSession<Receive, Send>,
        handling: suspend () -> Throwable?,
    ): Throwable? = coroutineScope {
        var failure: Throwable? = null
        val work = launch { failure = handling() }
        val watch = launch {
            session.awaitEnd()
            delay(endpoint.limits.handlerGrace)
            work.cancel()
        }
        work.join()
        watch.cancel()
        failure
    }

    private suspend fun admitted(call: ApplicationCall, request: Request): Reply? {
        val isUpgrade = request.headers.all(UPGRADE).any { value -> value.trim().equals(WEBSOCKET, ignoreCase = true) }
        if (!isUpgrade) return refused(RequestRead.Refused(upgradeRequired(), ServerCodes.UPGRADE_REQUIRED))
        return foreignOf(request) ?: authorized(call, request)
    }

    private suspend fun authorized(call: ApplicationCall, request: Request): Reply? =
        when (val admission = server.gate.admit(endpoint.security, request, outages)) {
            is Admission.Unavailable -> {
                outages.reply()
            }

            is Admission.Limited -> {
                context.log.locked(endpoint.name)
                context.problems.limited(ProblemReplies.secondsOf(admission.wait))
            }

            is Admission.Refused -> {
                context.log.unauthenticated(endpoint.name, admission.isForbidden)
                context.problems.refused(admission)
            }

            is Admission.Granted -> {
                checked(call, request.authorized(admission.principal, admission.principals))
            }
        }

    private fun foreignOf(request: Request): Reply? {
        if (origins.admits(request)) return null
        context.log.unauthenticated(endpoint.name, isForbidden = true)
        return context.problems.problem(HttpStatus.FORBIDDEN, ServerCodes.FORBIDDEN)
    }

    private fun refused(read: RequestRead.Refused): Reply {
        context.log.invalid(
            operation = endpoint.name,
            status = read.reply.status,
            code = read.code,
            violations = read.violations,
        )
        return read.reply
    }

    private suspend fun checked(call: ApplicationCall, request: Request): Reply? {
        if (slots.isFull) return overloaded()
        val checked = attempted { withPrincipalOf(request) { endpoint.admission(request) } }
        val refusal = checked.getOrElse { failure -> failed(failure) }
        if (refusal == null) call.attributes.put(REQUEST, request)
        return refusal
    }

    private fun failed(failure: Throwable): Reply {
        reported(failure)
        return context.problems.internal()
    }

    private fun reported(failure: Throwable) {
        telemetry.failed(endpoint.name, failure)
        context.log.failed(endpoint.name, failure)
    }

    private suspend fun <T> withPrincipalOf(request: Request, block: suspend () -> T): T {
        val principal = request.principal ?: return block()
        return withPrincipal(principal) { block() }
    }

    private suspend fun handle(session: TypedSession<Receive, Send>, request: Request) {
        withPrincipalOf(request) { endpoint.handler(session) }
    }

    private fun overloaded(): Reply {
        context.log.overloaded(endpoint.name)
        return context.problems.problem(
            status = HttpStatus.SERVICE_UNAVAILABLE,
            code = ServerCodes.OVERLOADED,
            headers = listOf("Retry-After" to RETRY_AFTER),
        )
    }

    private fun upgradeRequired() = context.problems.problem(
        status = HttpStatus.UPGRADE_REQUIRED,
        code = ServerCodes.UPGRADE_REQUIRED,
        headers = listOf("Upgrade" to WEBSOCKET),
    )

    private companion object {
        val REQUEST: AttributeKey<Request> = AttributeKey("kapi.channel.request")
    }
}
