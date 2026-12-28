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
import com.davils.kapi.runtime.server.ServerSettings
import com.davils.kapi.runtime.server.operation.Operation
import com.davils.kapi.runtime.server.operation.RateLimitKey
import com.davils.kapi.runtime.server.problem.ServerCodes
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.reply.ReplyBody
import com.davils.kapi.runtime.server.request.Request
import com.davils.kontinuity.bulkhead.Bulkhead
import com.davils.kontinuity.bulkhead.bulkhead
import com.davils.kontinuity.core.Environment
import com.davils.kontinuity.core.environment
import com.davils.kontinuity.ratelimiter.rateLimiterConfig
import com.davils.kontinuity.ratelimiter.tokenBucket
import kotlin.time.Duration

private const val BULKHEAD: String = "kapi-server-operations"
private const val STREAM_BULKHEAD: String = "kapi-server-streams"
private const val LIMITER: String = "kapi-server-callers"
private const val OPERATION_LIMITER: String = "kapi-server-operation-callers"
private const val RETRY_AFTER: String = "Retry-After"

internal class OperationGuard(
    settings: ServerSettings,
    operation: Operation,
    context: ServerContext,
) {
    private val problems: ProblemReplies = context.problems

    private val log: ServerLog = context.log

    private val name: String = operation.name

    private val environment: Environment = environmentOf(settings)

    private val waits: RetryWaits = RetryWaits(settings.entropy)

    private val isStreaming: Boolean = operation.isStreaming

    private val requests: Bulkhead = bulkheadOf(named(BULKHEAD), context.limits.maxConcurrentRequests)

    private val streams: Bulkhead = bulkheadOf(named(STREAM_BULKHEAD), context.limits.maxConcurrentStreams)

    private val server: CallerLimit? = settings.rateLimit?.let { config ->
        val limiters = CallerLimiters.of(named(LIMITER), config, environment)
        CallerLimit(limiters, RateLimitKey.Caller, config.limitRefreshPeriod)
    }

    private val own: CallerLimit? = operation.rateLimit?.let { limit ->
        val config = rateLimiterConfig {
            limitForPeriod = limit.requests
            limitRefreshPeriod = limit.per
            timeout = Duration.ZERO
            algorithm = tokenBucket(burst = limit.requests)
        }
        CallerLimit(CallerLimiters.of(named(OPERATION_LIMITER), config, environment), limit.key, limit.per)
    }

    suspend fun guarded(request: Request, ticket: Ticket, block: suspend () -> Reply): Reply {
        val refusal = refusalOf(listOfNotNull(server, own).filterNot(::isEarly), request)
        return refusal ?: entered(ticket, block)
    }

    fun early(request: Request): Reply? = refusalOf(listOfNotNull(own).filter(::isEarly), request)

    suspend fun entered(ticket: Ticket, block: suspend () -> Reply): Reply {
        val isPlaced = ticket.request.take(requests) && (!isStreaming || ticket.stream.take(streams))
        if (isPlaced) return block()
        return overloaded()
    }

    fun placed(reply: Reply, ticket: Ticket): Reply {
        if (reply.body !is ReplyBody.Stream) return reply
        val isPlaced = ticket.stream.take(streams)
        if (isPlaced) ticket.request.leave()
        return reply.takeIf { isPlaced } ?: overloaded()
    }

    private fun isEarly(limit: CallerLimit): Boolean = limit.key == RateLimitKey.Address

    private fun refusalOf(limits: List<CallerLimit>, request: Request): Reply? {
        val refusing = limits.firstOrNull { limit -> !limit.admits(request) } ?: return null
        log.rateLimited(name, refusing.key)
        return problems.limited(refusing.retryAfter)
    }

    private fun overloaded(): Reply {
        log.overloaded(name)
        return problems.problem(
            status = HttpStatus.SERVICE_UNAVAILABLE,
            code = ServerCodes.OVERLOADED,
            headers = listOf(RETRY_AFTER to waits.next()),
        )
    }

    private fun named(component: String): String = InstanceNames.of(component, name)

    private fun bulkheadOf(name: String, places: Int): Bulkhead = bulkhead(name = name, environment = environment) {
        maxConcurrentCalls = places
        maxWaitDuration = Duration.ZERO
    }

    private companion object {
        fun environmentOf(settings: ServerSettings): Environment = environment {
            val telemetry = settings.telemetry
            tracer = telemetry.tracer
            telemetry.meters?.let { registry -> meters(registry) }
            telemetry.events?.let { bus -> events(bus) }
        }
    }
}
