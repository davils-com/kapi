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
import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.ServerLine
import com.davils.kapi.mcp.client.process.ProcessLineSettings
import com.davils.knot.process.Command
import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessLauncher
import com.davils.kore.core.outcome.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TOO_OFTEN: String = "The program was started too often"

internal class ProgramLine(
    private val launcher: ProcessLauncher,
    private val scope: CoroutineScope,
    private val settings: ProcessLineSettings,
) : ServerLine {
    private val turn: Mutex = Mutex()

    private val starts: Quota = Quota(
        most = settings.maxStarts,
        period = settings.startPeriod,
        timeSource = settings.timeSource,
    )

    private val running: MutableStateFlow<Running?> = MutableStateFlow(null)

    override suspend fun open(receiver: LineReceiver): RemoteFailure? = when (val found = Programs.command(settings)) {
        is Outcome.Failure -> found.failure
        is Outcome.Success -> exclusive { start(found.value, receiver) }
    }

    override suspend fun send(message: String): RemoteFailure? {
        val program = running.value ?: return Refusals.NOT_RUNNING
        return program.send(message)
    }

    override suspend fun close() {
        exclusive { end() }
    }

    override fun toString(): String = "ProgramLine($settings)"

    private suspend fun <T> exclusive(block: suspend () -> T): T =
        withContext(NonCancellable) { turn.withLock { block() } }

    private suspend fun start(command: Command, receiver: LineReceiver): RemoteFailure? {
        end()
        if (!starts.take()) return RemoteFailure.Unreachable(TOO_OFTEN)
        val process = launcher.open(command, settings.lifetime)
        val refusal = Refusals.of(process)
        if (refusal == null) running.value = watch(process, receiver)
        return refusal
    }

    private suspend fun end() {
        val program = running.getAndUpdate { null }
        program?.end()
    }

    private fun watch(process: InteractiveProcess, receiver: LineReceiver): Running {
        val reading = Reading(process = process, receiver = receiver, settings = settings)
        val job = scope.launch(start = CoroutineStart.UNDISPATCHED) { reading.run() }
        return Running(process = process, reading = job, grace = settings.exitGrace)
    }
}
