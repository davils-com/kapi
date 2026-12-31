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

package com.davils.kapi.mcp.protocol.client.internal

import com.davils.kapi.mcp.core.call.ProgressSink
import com.davils.kapi.mcp.protocol.client.AskFailure
import com.davils.kapi.mcp.protocol.client.ServerIntroduction
import com.davils.kapi.mcp.protocol.core.Party
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.map
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.shared.RequestOptions
import io.modelcontextprotocol.kotlin.sdk.types.McpException
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.Progress
import io.modelcontextprotocol.kotlin.sdk.types.RequestResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Duration

private const val MAX_REPORTS: Int = 64

private val QUIET: RequestOptions = RequestOptions(timeout = Duration.INFINITE)

@OptIn(ExperimentalAtomicApi::class)
internal class Link<F : Any>(private val client: Client, private val wire: Wire<F>) {
    private val closed: AtomicBoolean = AtomicBoolean(false)

    private val over: CompletableDeferred<Unit> = CompletableDeferred()

    val version: String? get() = client.protocolVersion

    suspend fun open(timeout: Duration): Outcome<ServerIntroduction, AskFailure<F>> {
        val opened = answered(timeout) { client.connect(wire) }
        if (opened is Outcome.Failure) close()
        return opened.map { introduction() }
    }

    suspend fun ask(
        method: String,
        params: JsonObject,
        timeout: Duration,
        progress: ProgressSink?,
    ): Outcome<JsonObject, AskFailure<F>> {
        val request = Envelope.wrapped(method, params)
        val asked = when (progress) {
            null -> answered(timeout) { client.request<RequestResult>(request, QUIET) }
            is ProgressSink -> answered(timeout) { relayed(progress) { options -> client.request(request, options) } }
        }
        return asked.map(SdkMessages::resultOf)
    }

    suspend fun receive(message: Message) {
        wire.deliver(message)
    }

    suspend fun close() {
        closed.store(true)
        try {
            val _ = attempted { client.close() }
        } finally {
            over.complete(Unit)
        }
    }

    private suspend fun <T : Any> answered(timeout: Duration, question: suspend () -> T): Outcome<T, AskFailure<F>> {
        val asked = attempted { withTimeoutOrNull(timeout) { untilOver(question) } }
        return asked.fold(
            onSuccess = { answer ->
                answer?.let { value -> Outcome.Success(value) } ?: Outcome.Failure(AskFailure.TimedOut)
            },
            onFailure = { failure -> Outcome.Failure(failureOf(failure)) },
        )
    }

    private suspend fun <T : Any> untilOver(question: suspend () -> T): T = coroutineScope {
        val asked = async { question() }
        val answer = select<T?> {
            asked.onAwait { answer -> answer }
            over.onAwait { null }
        }
        asked.cancel()
        checkNotNull(answer) { "The conversation is over" }
    }

    private suspend fun relayed(
        sink: ProgressSink,
        question: suspend (RequestOptions) -> RequestResult,
    ): RequestResult = coroutineScope {
        val reports = Channel<Progress?>(MAX_REPORTS, BufferOverflow.DROP_OLDEST)
        val _ = launch { relay(reports, sink) }
        val take: (Progress) -> Unit = { report ->
            val _ = reports.trySend(report)
        }
        val result = question(RequestOptions(onProgress = take, timeout = Duration.INFINITE))
        reports.send(null)
        result
    }

    private suspend fun relay(reports: ReceiveChannel<Progress?>, sink: ProgressSink) {
        var next = reports.receive()
        while (next != null) {
            val report = next
            val _ = attempted {
                sink.report(done = report.progress, total = report.total, message = report.message)
            }
            next = reports.receive()
        }
    }

    private fun failureOf(failure: Throwable): AskFailure<F> {
        val causes = generateSequence(failure, Throwable::cause)
        val lost = causes.firstOrNull { cause -> cause is UndeliveredException } as? UndeliveredException
        val undelivered = lost?.let(wire::take)
        val refused = (failure as? McpException)?.let(::refusalOf)
        return undelivered?.let { cause -> AskFailure.Undelivered(cause) }
            ?: AskFailure.Closed.takeIf { closed.load() }
            ?: refused
            ?: AskFailure.Unusable
    }

    private fun refusalOf(failure: McpException): AskFailure<Nothing>? {
        if (SdkMessages.isUnreadable(failure.code)) return null
        val refusal = ProtocolFailure(failure.code, failure.message.orEmpty(), failure.data)
        return AskFailure.TimedOut.takeIf { SdkMessages.isExpired(failure) } ?: AskFailure.Refused(refusal)
    }

    private fun introduction(): ServerIntroduction = ServerIntroduction(
        version = client.protocolVersion.orEmpty(),
        server = Party.ofOrNull(McpJson.encodeToJsonElement(client.serverVersion)),
        capabilities = McpJson.encodeToJsonElement(client.serverCapabilities) as JsonObject,
        instructions = client.serverInstructions,
    )
}
