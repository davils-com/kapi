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

package com.davils.kapi.mcp.client.internal.http

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.internal.Carrier
import com.davils.kapi.mcp.client.internal.Inlet
import com.davils.kapi.mcp.client.internal.Setback
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.runtime.client.ApiClient
import com.davils.kapi.runtime.client.call.Call
import com.davils.kapi.runtime.client.call.Exchange
import com.davils.kapi.runtime.client.stream.bytes
import com.davils.kapi.runtime.core.response.Headers
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)
internal class HttpCarrier(
    private val settings: ConnectionSettings,
    private val client: ApiClient,
    private val calls: HttpCalls,
) : Carrier {
    private val inlet: AtomicReference<Inlet?> = AtomicReference(null)

    private val session: AtomicReference<HttpSession?> = AtomicReference(null)

    override suspend fun start(inlet: Inlet): Setback? {
        this.inlet.store(inlet)
        return null
    }

    override suspend fun send(message: Message): Setback? = when (message) {
        is Message.Request -> asked(message)
        is Message.Answer, is Message.Notification -> session.load()?.let { held -> told(message, held) }
    }

    override fun isHandshakeLikely(failure: Setback?): Boolean {
        val rejected = failure?.failure as? RemoteFailure.Rejected
        return rejected?.status in clientErrors
    }

    override suspend fun listen(opened: () -> Unit): Setback {
        val reader = AnswerReader(
            request = unasked,
            settings = settings,
            hasSession = true,
            opened = opened,
            deliver = { message, _ -> inlet.load()?.receive(message) },
        )
        return exchanged(calls.listening(session.load()), reader) ?: Setback(RemoteFailure.Unsupported)
    }

    override suspend fun end() {
        val held = session.exchange(null)?.takeIf { found -> found.id != null } ?: return
        val _ = withTimeoutOrNull(settings.closeTimeout) {
            calls.farewell(held).map { call -> client.execute(call) }
        }
    }

    private suspend fun asked(request: Message.Request): Setback? {
        val held = session.load()
        val reader = AnswerReader(
            request = request,
            settings = settings,
            hasSession = held != null,
            deliver = { message, headers -> arrived(request, message, headers) },
        )
        var setback = exchanged(calls.question(request, held), reader)
        var left = settings.limits.maxResumptions
        while (held != null && left > 0 && isResumable(setback, reader)) {
            left -= 1
            delay(reader.pause)
            setback = exchanged(calls.resumption(request, held, reader.last), reader)
        }
        return setback
    }

    private fun isResumable(setback: Setback?, reader: AnswerReader): Boolean =
        setback?.isPassing == true && reader.last.isNotEmpty()

    private suspend fun exchanged(call: Outcome<Call, Setback>, reader: AnswerReader): Setback? = when (call) {
        is Outcome.Failure -> {
            call.failure
        }

        is Outcome.Success -> {
            val _ = client.bytes(call.value, reader::opened).firstOrNull(reader::isDone)
            reader.setback()
        }
    }

    private suspend fun arrived(request: Message.Request, message: Message, headers: Headers) {
        if (request.method == MethodNames.INITIALIZE && message is Message.Answer) {
            session.store(HttpSession.of(message, headers))
        }
        inlet.load()?.receive(message)
    }

    private suspend fun told(message: Message, held: HttpSession): Setback? =
        when (val call = calls.report(message, held)) {
            is Outcome.Failure -> call.failure
            is Outcome.Success -> told(client.execute(call.value))
        }

    private fun told(exchange: Exchange): Setback? = when (exchange) {
        is Exchange.Failed -> Setbacks.of(exchange.failure)
        is Exchange.Answered -> Setbacks.of(exchange, hasSession = true).takeUnless { isTaken(exchange) }
    }

    private fun isTaken(exchange: Exchange.Answered): Boolean = Setbacks.isSuccess(exchange.status)

    private companion object {
        private val clientErrors: IntRange = 400..499

        private val unasked: Message.Request = Message.Request(JsonNull, "listen", JsonObject(emptyMap()))
    }
}
