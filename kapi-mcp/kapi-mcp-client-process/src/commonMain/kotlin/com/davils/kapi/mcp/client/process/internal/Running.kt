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
import com.davils.knot.process.ProcessLimits
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.bytestring.encodeToByteString
import kotlin.time.Duration

private const val TOO_LARGE: String = "The message is too large for a program"

internal class Running(
    private val process: InteractiveProcess,
    private val reading: Job,
    private val grace: Duration,
) {
    suspend fun send(message: String): RemoteFailure? {
        val bytes = "$message\n".encodeToByteString()
        if (bytes.size > ProcessLimits.MAX_INPUT_BYTES) return RemoteFailure.Unreachable(TOO_LARGE)
        val isWritten = process.write(bytes)
        return Refusals.NOT_RUNNING.takeUnless { isWritten }
    }

    suspend fun end() {
        process.closeInput()
        val _ = withTimeoutOrNull(grace) { reading.join() }
        process.terminate()
        val _ = withTimeoutOrNull(grace) { reading.cancelAndJoin() }
    }
}
