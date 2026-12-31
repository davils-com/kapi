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

package com.davils.kapi.mcp.client.process.fixture

import com.davils.knot.process.Command
import com.davils.knot.process.InteractiveProcess
import com.davils.knot.process.ProcessLauncher
import com.davils.knot.process.ProcessOutput
import com.davils.knot.process.ProcessResult
import com.davils.knot.testing.ScriptedLauncher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.io.bytestring.ByteString
import kotlin.time.Duration

internal class Patient(private val wait: suspend () -> ProcessResult) : ProcessLauncher by ScriptedLauncher() {
    override suspend fun open(command: Command, lifetime: Duration): InteractiveProcess = Waiting(command, wait)

    private class Waiting(
        override val command: Command,
        private val wait: suspend () -> ProcessResult,
    ) : InteractiveProcess {
        override val output: Flow<ProcessOutput> = emptyFlow()

        override suspend fun write(bytes: ByteString): Boolean = false

        override fun closeInput() = Unit

        override suspend fun await(): ProcessResult = wait()

        override suspend fun terminate() = Unit
    }
}
