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
import com.davils.kapi.mcp.client.process.ProcessLineSettings
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.runtime.core.security.Secret
import com.davils.knot.environment.Environment
import com.davils.knot.environment.environment
import com.davils.knot.process.Command
import com.davils.knot.process.command
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.outcome.Outcome

internal object Programs {
    suspend fun command(settings: ProcessLineSettings): Outcome<Command, RemoteFailure> {
        val program = settings.endpoint as RemoteEndpoint.Process
        val secrets = mutableMapOf<String, String>()
        val missing = program.secretVariables.entries.firstOrNull { [variable, name] ->
            val secret = secretOrNull(settings, name)
            secret?.let { found -> secrets[variable] = found.reveal() }
            secret == null
        }
        return missing?.let { [_, name] -> Outcome.Failure(RemoteFailure.SecretMissing(name)) }
            ?: Outcome.Success(command(program = program, base = settings.environment, secrets = secrets))
    }

    fun command(program: RemoteEndpoint.Process, base: Environment, secrets: Map<String, String>): Command =
        command(program.executable) {
            arguments(program.arguments)
            workingDirectory = program.workingDirectory
            environment = environment(base) { variables(program.variables + secrets) }
        }

    private suspend fun secretOrNull(settings: ProcessLineSettings, name: String): Secret? {
        val found = attempted { settings.secrets?.secret(name) }
        return found.getOrNull()
    }
}
