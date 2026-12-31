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

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.server.Conversation
import com.davils.kapi.mcp.protocol.server.Introduction
import com.davils.kapi.mcp.protocol.server.Outlet
import com.davils.kapi.mcp.server.endpoint.EndpointSettings
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.principal.Principal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val HANDOVER: Duration = 30.seconds

internal class SingleRuns(
    private val methods: Methods,
    private val introductions: Introductions,
    private val replies: Replies,
    private val settings: EndpointSettings,
    private val scope: CoroutineScope,
) {
    suspend fun reply(message: Message.Request, flight: Flight): Reply {
        val run = SingleRun(message) { outlet -> conversationOf(message, flight, outlet) }
        try {
            run.start()
            val first = firstOf(run, message.method)
            if (first?.isAnswer == true) return replies.answered(first)
            return replies.streaming(run.handOver(first, scope, HANDOVER))
        } finally {
            withContext(NonCancellable) { run.leave() }
        }
    }

    private suspend fun firstOf(run: SingleRun, method: String): Outgoing? = when (replies.isStreamed(method)) {
        true -> settings.streamAfter.takeIf(Duration::isPositive)?.let { patience -> run.next(patience) }
        false -> run.answer()
    }

    private fun introductionFor(method: String, principal: Principal?): Introduction {
        val discovered = introductions.takeIf { method == MethodNames.DISCOVER }?.of(principal)
        val greeted = introductions.takeIf { method == MethodNames.INITIALIZE }?.silent(principal)
        return discovered ?: greeted ?: introductions.brief
    }

    private fun conversationOf(message: Message.Request, flight: Flight, outlet: Outlet): Conversation = Conversation(
        introduction = introductionFor(message.method, flight.principal),
        service = { request, client -> methods.serve(request, client, flight) },
        outlet = outlet,
        context = settings.context,
    )
}
