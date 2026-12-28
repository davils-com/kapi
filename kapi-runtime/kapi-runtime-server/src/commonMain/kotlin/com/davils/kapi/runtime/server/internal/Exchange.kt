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
import com.davils.kapi.runtime.server.admission.AdmissionDecision
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.request.BodyRefusedException
import com.davils.kapi.runtime.server.request.Request
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.traced
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.principal.withPrincipal
import io.ktor.server.application.ApplicationCall
import kotlin.time.Duration

private const val SPAN: String = "kapi.server.request"

private const val VARY: String = "Vary"

private const val ACCEPT: String = "accept"

internal class Exchange(private val server: ApiServer, private val operation: Operation) {
    private val context = server.contextOf(operation)

    private val telemetry = server.telemetry

    private val reader = RequestReader(
        context = context,
        settings = server.settings,
        credentialHeaders = CredentialHeaders.of(operation.security),
    )

    private val outages = Outages(server, operation.name)

    private val writer = ReplyWriter(context.codecs, server.settings.heartbeat)

    private val deliveries = Deliveries(
        server = server,
        operation = operation,
        outages = outages,
        context = context,
    )

    private val streams = ReplyStreams(server, operation.name, context.limits.maxStreamIdle)

    private val guard = OperationGuard(
        settings = server.settings,
        operation = operation,
        context = context,
    )

    val broken: QueryAnswer = QueryAnswer(refuses = reader::refuses, serve = ::serve)

    suspend fun serve(call: ApplicationCall) {
        val started = telemetry.timeSource.markNow()
        val ticket = Ticket(Departure.of(call))
        try {
            val reply = telemetry.tracer.traced(SPAN, SpanKind.Server) { span ->
                span.attribute(key = "kapi.operation", value = operation.name)
                span.attribute(key = "http.request.method", value = operation.method)
                telemetry.attributes.forEach { [key, value] -> span.attribute(key = key, value = value) }
                val answer = answer(call, ticket)
                span.attribute(key = "http.response.status_code", value = answer.status.toString())
                answer
            }
            telemetry.served(
                operation = operation.name,
                method = operation.method,
                status = reply.status,
                duration = started.elapsedNow(),
            )
            writer.write(call, reply)
            ticket.complete(reply.status)
        } finally {
            ticket.leave()
        }
    }

    private suspend fun answer(call: ApplicationCall, ticket: Ticket): Reply {
        val admission = server.settings.admission
        val refusal = admission?.let { reader.refusalOf(call) }
        if (admission == null || refusal != null) return refusal?.let(::refused) ?: read(call, ticket)
        val decided = attempted { admission.admit(operation, reader.fieldsOf(call), reader.peerOf(call)) }
        return decided.fold(onSuccess = { decision -> decided(call, ticket, decision) }, onFailure = ::failed)
    }

    private suspend fun decided(call: ApplicationCall, ticket: Ticket, decision: AdmissionDecision): Reply =
        when (decision) {
            is AdmissionDecision.Admitted -> {
                ticket.hold(decision.permit)
                read(call, ticket)
            }

            is AdmissionDecision.Rejected -> {
                context.log.notAdmitted(operation.name, decision.status)
                context.problems.problem(
                    status = decision.status,
                    code = ServerCodes.NOT_ADMITTED,
                    headers = decision.headers,
                )
            }
        }

    private suspend fun read(call: ApplicationCall, ticket: Ticket): Reply =
        when (val read = reader.read(call = call, operation = operation.name, route = operation.route)) {
            is RequestRead.Refused -> refused(read)
            is RequestRead.Read -> guard.early(read.request) ?: verified(read.request, ticket)
        }

    private fun refused(read: RequestRead.Refused): Reply {
        context.log.invalid(
            operation = operation.name,
            status = read.reply.status,
            code = read.code,
            violations = read.violations,
        )
        return read.reply
    }

    private fun refused(status: Int, code: String): Reply =
        refused(RequestRead.Refused(context.problems.problem(status, code), code))

    private suspend fun verified(request: Request, ticket: Ticket): Reply {
        if (!operation.isDelivery) return admitted(request, ticket)
        return guard.entered(ticket) {
            deliveries.verify(request) { delivered -> admitted(delivered, ticket) }
        }
    }

    private suspend fun admitted(request: Request, ticket: Ticket): Reply =
        when (val admission = server.gate.admit(operation.security, request, outages)) {
            is Admission.Granted -> {
                varied(request, protected(request.authorized(admission.principal, admission.principals), ticket))
            }

            is Admission.Unavailable -> {
                outages.reply()
            }

            is Admission.Limited -> {
                context.log.locked(operation.name)
                context.problems.limited(ProblemReplies.secondsOf(admission.wait))
            }

            is Admission.Refused -> {
                context.log.unauthenticated(operation.name, admission.isForbidden)
                context.problems.refused(admission)
            }
        }

    private suspend fun protected(request: Request, ticket: Ticket): Reply =
        guard.guarded(request, ticket) { handled(request, ticket) }

    private suspend fun handled(request: Request, ticket: Ticket): Reply {
        val started = telemetry.timeSource.markNow()
        request.state.handled()
        val result = attempted { writer.encoded(invoke(request)) }
        val worked = started.elapsedNow() - request.body.waited
        ticket.handled(worked.takeUnless { request.state.isRefused } ?: Duration.ZERO)
        val reply = result.getOrElse { failure -> failed(failure) }
        return streams.guarded(guard.placed(reply, ticket), request.principal, ticket)
    }

    private suspend fun invoke(request: Request): Reply {
        val principal = request.principal ?: return operation.handler(request)
        return withPrincipal(principal) { operation.handler(request) }
    }

    private fun failed(failure: Throwable): Reply {
        if (failure is BodyRefusedException) return refused(failure.status, failure.code)
        telemetry.failed(operation.name, failure)
        context.log.failed(operation.name, failure)
        return context.problems.internal()
    }

    private fun varied(request: Request, reply: Reply): Reply {
        if (!request.state.isNegotiated) return reply
        return reply.withDefaultHeader(name = VARY, value = ACCEPT)
    }
}
