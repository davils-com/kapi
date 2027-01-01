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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.kapi.mcp.server.internal

import com.davils.kapi.mcp.core.call.CallContext
import com.davils.kapi.mcp.core.call.Caller
import com.davils.kapi.mcp.core.call.callContext
import com.davils.kapi.mcp.protocol.core.ProtocolVersions
import com.davils.kapi.mcp.protocol.core.RequestMeta
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.InputQuestion
import com.davils.kapi.mcp.protocol.server.ClientLine
import com.davils.kapi.mcp.server.LoggingSettings
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.outcomeOf
import com.davils.kore.core.validation.report.ValidationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration

internal class Inquiry(
    request: Message.Request,
    private val meta: RequestMeta,
    flight: Flight,
    private val client: ClientLine,
    logging: LoggingSettings,
) {
    val id: JsonPrimitive = request.id

    val method: String = request.method

    val params: JsonObject = request.params

    val capabilities: JsonObject = client.capabilities

    val isStateless: Boolean = client.version == ProtocolVersions.STATELESS

    val origin: CoroutineContext = flight.origin

    private val silence: AtomicBoolean = AtomicBoolean(false)

    val watch: SessionWatch? = flight.watch.takeUnless { isStateless }

    private val volume: Volume? = flight.volume.takeUnless { isStateless }

    val sessionHandlers: Map<String, Handler> = watch?.handlers.orEmpty() + volume?.handlers.orEmpty()

    private val notes: LogNotes? = (volume?.level ?: meta.logLevel?.takeIf { isStateless && logging.isEnabled })
        ?.let { level -> LogNotes(this, level, logging.maxEntries) }

    val caller: Caller = Caller(
        principal = flight.principal,
        clientName = client.client?.name,
        clientVersion = client.client?.version,
    )

    fun context(round: Round = Round.FIRST): Outcome<CallContext, ProtocolFailure> =
        outcomeOf<ValidationException, _, _>(
            failure = { _ -> ProtocolFailure.invalidParams("The metadata of the request is too large") },
        ) {
            val sink = meta.progressToken?.let { token -> ProgressNotes(this, token) }
            callContext {
                caller = this@Inquiry.caller
                metadata = meta.metadata
                depth = meta.depth
                answers = round.answers
                state = round.state
                askable = Abilities.askableOf(capabilities)
                sink?.let(::onProgress)
                notes?.let { found -> onLog(found.level, found) }
            }
        }

    suspend fun notify(method: String, params: JsonObject) {
        if (!silence.load()) client.notify(method, params)
    }

    fun quiet() {
        silence.store(true)
    }

    suspend fun ask(question: InputQuestion, timeout: Duration): Outcome<JsonObject, ProtocolFailure> =
        client.ask(question, timeout)
}
