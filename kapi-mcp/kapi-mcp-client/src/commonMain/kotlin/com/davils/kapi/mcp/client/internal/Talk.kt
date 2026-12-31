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

package com.davils.kapi.mcp.client.internal

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.internal.listening.Receipts
import com.davils.kapi.mcp.protocol.client.AskFailure
import com.davils.kapi.mcp.protocol.client.ClientProfile
import com.davils.kapi.mcp.protocol.client.Conversation
import com.davils.kapi.mcp.protocol.client.Desk
import com.davils.kapi.mcp.protocol.client.ServerIntroduction
import com.davils.kapi.mcp.protocol.core.MethodNames
import com.davils.kapi.mcp.protocol.core.json.SubscriptionJson
import com.davils.kapi.mcp.protocol.core.message.ErrorCodes
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.ProtocolFailure
import com.davils.kapi.mcp.protocol.core.request.SubscriptionFilter
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import com.davils.kore.core.outcome.mapFailure
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration

private const val ENDED: String = "The server ended the connection"

private const val UNUSABLE: String = "The answer is not one the protocol has"

@OptIn(DavilsInternal::class)
internal class Talk(
    profile: ClientProfile,
    desk: Desk,
    context: CoroutineContext,
    private val carrier: Carrier,
    private val receipts: Receipts,
    patience: Duration,
    private val lost: (Talk) -> Unit,
) : Inlet {
    private val ending: Ending = Ending()

    private val conversation: Conversation<Setback> = Conversation(
        profile = profile,
        desk = desk,
        outlet = NotingCarrier(carrier, receipts, patience),
        context = context,
    )

    suspend fun open(): Outcome<ServerIntroduction, Setback> {
        val failure = carrier.start(this) ?: return conversation.open().mapFailure { found ->
            Setback(RemoteFailure.Unsupported).takeIf { found == AskFailure.Unusable } ?: setbackOf(found)
        }
        return Outcome.Failure(failure)
    }

    suspend fun ask(question: Question): Outcome<JsonObject, Setback> {
        val answer = conversation.ask(
            method = question.method,
            params = question.params,
            timeout = question.timeout,
            progress = question.sink,
        )
        return answer.mapFailure(::setbackOf)
    }

    suspend fun listen(
        filter: SubscriptionFilter,
        timeout: Duration,
        heard: (SubscriptionFilter) -> Unit,
    ): Outcome<JsonObject, Setback> = receipts.awaiting(filter, heard) {
        ask(Question(method = MethodNames.LISTEN, params = SubscriptionJson.write(filter), timeout = timeout))
    }

    suspend fun hear(opened: () -> Unit): Setback =
        ending.orNull { carrier.listen(opened) } ?: setbackOf(AskFailure.Closed)

    suspend fun close() {
        ending.come()
        conversation.close()
        carrier.end()
    }

    override suspend fun receive(message: Message) {
        conversation.receive(message)
    }

    override suspend fun ended() {
        lost(this)
        ending.come()
        conversation.close()
    }

    private fun setbackOf(failure: AskFailure<Setback>): Setback = when (failure) {
        is AskFailure.Refused -> Setback(refusalOf(failure.failure))
        is AskFailure.Undelivered -> failure.cause
        AskFailure.TimedOut -> Setback(RemoteFailure.TimedOut)
        AskFailure.Closed -> Setback(RemoteFailure.Unreachable(ENDED), isPassing = true)
        AskFailure.Unusable -> Setback(RemoteFailure.Malformed(UNUSABLE))
    }

    private fun refusalOf(failure: ProtocolFailure): RemoteFailure =
        RemoteFailure.Unsupported.takeIf { failure.code == ErrorCodes.UNSUPPORTED_VERSION }
            ?: RemoteFailure.Refused(failure.code, failure.message, failure.data)
}
