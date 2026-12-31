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

package com.davils.kapi.mcp.client.process.internal

import com.davils.kapi.mcp.client.LineReceiver
import com.davils.kapi.mcp.client.process.ProcessLineSettings
import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessOutput
import com.davils.knot.process.ProcessStream
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield

internal class Reading(
    private val process: InteractiveProcess,
    private val receiver: LineReceiver,
    private val settings: ProcessLineSettings,
) {
    private val messages: LineSplitter = LineSplitter(settings.maxMessageBytes)

    private val log: LogTap = LogTap(settings)

    suspend fun run() {
        try {
            yield()
            val _ = attempted { read() }
        } finally {
            withContext(NonCancellable) { finish() }
        }
    }

    private suspend fun read() {
        val pieces = process.output.takeWhile(::take)
        pieces.collect()
        pass(messages.rest())
    }

    private suspend fun take(piece: ProcessOutput): Boolean = when (piece.stream) {
        ProcessStream.Output -> {
            deliver(messages.split(piece.bytes))
        }

        ProcessStream.Error -> {
            log.take(piece.bytes)
            true
        }
    }

    private suspend fun deliver(lines: List<Line>): Boolean {
        val whole = lines.takeWhile { line -> !line.isCut }
        pass(whole)
        return whole.size == lines.size
    }

    private suspend fun pass(lines: List<Line>) {
        lines.mapNotNull(Line::message).forEach { message -> receiver.receive(message) }
    }

    private suspend fun finish() {
        log.end()
        process.closeInput()
        val _ = attempted { withTimeoutOrNull(settings.exitGrace) { process.await() } }
        val _ = attempted { process.terminate() }
        val _ = attempted { receiver.ended() }
    }
}
