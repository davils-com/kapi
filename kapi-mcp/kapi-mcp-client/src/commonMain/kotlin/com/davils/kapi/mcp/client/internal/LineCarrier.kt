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

import com.davils.kapi.mcp.client.ConnectionSettings
import com.davils.kapi.mcp.client.LineReceiver
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.ServerLine
import com.davils.kapi.mcp.protocol.core.message.Message
import com.davils.kapi.mcp.protocol.core.message.MessageReader
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.awaitCancellation

private const val BROKEN: String = "The line to the server failed"

@OptIn(DavilsInternal::class)
internal class LineCarrier(private val line: ServerLine, settings: ConnectionSettings) : Carrier {
    private val reader: MessageReader = MessageReader(settings.codecs)

    private val limit: Int = settings.limits.maxMessageBytes

    override suspend fun start(inlet: Inlet): Setback? = guarded { line.open(receiverOf(inlet)) }

    override suspend fun send(message: Message): Setback? = guarded { line.send(message.toJson().toString()) }

    override fun isHandshakeLikely(failure: Setback?): Boolean = failure == null

    override suspend fun listen(opened: () -> Unit): Setback {
        opened()
        awaitCancellation()
    }

    override suspend fun end() {
        val _ = attempted { line.close() }
    }

    private suspend fun guarded(block: suspend () -> RemoteFailure?): Setback? {
        val failure = attempted { block() }.getOrElse { RemoteFailure.Unreachable(BROKEN) }
        return failure?.let(Setback::ofLine)
    }

    private fun isWithinLimit(message: String): Boolean =
        message.length <= limit && message.encodeToByteArray().size <= limit

    private fun receiverOf(inlet: Inlet): LineReceiver = object : LineReceiver {
        override suspend fun receive(message: String) {
            val read = message.takeIf(::isWithinLimit)?.let(reader::read)
            if (read is Outcome.Success) inlet.receive(read.value)
        }

        override suspend fun ended() {
            inlet.ended()
        }
    }
}
