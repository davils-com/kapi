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

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessResult
import com.davils.knot.process.StartFailure
import com.davils.kore.core.failure.attempted
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

private const val FAILED: String = "The program could not be started"

private val texts: Map<StartFailure, String> = mapOf(
    StartFailure.NotFound to "The program was not found",
    StartFailure.NotExecutable to "The program may not be run",
    StartFailure.Refused to "The program or its environment was refused",
    StartFailure.Failed to FAILED,
)

internal object Refusals {
    val NOT_RUNNING: RemoteFailure = RemoteFailure.Unreachable("The program is not running")

    suspend fun of(process: InteractiveProcess): RemoteFailure? {
        val early = attempted { earlyResult(process) }
        return early.fold(onSuccess = ::refusalOf, onFailure = { RemoteFailure.Unreachable(FAILED) })
    }

    private fun refusalOf(result: ProcessResult?): RemoteFailure? {
        val refused = result as? ProcessResult.NotStarted
        return refused?.let { RemoteFailure.Unreachable(texts.getValue(refused.reason)) }
    }

    private suspend fun earlyResult(process: InteractiveProcess): ProcessResult? = coroutineScope {
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { process.await() }
        val result = waiting.takeIf { it.isCompleted }?.await()
        waiting.cancel()
        result
    }
}
