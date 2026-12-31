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

package com.davils.kapi.mcp.client.process

import com.davils.kapi.mcp.client.RemoteFailure
import com.davils.kapi.mcp.client.SecretSource
import com.davils.kapi.mcp.client.process.fixture.Heard
import com.davils.kapi.mcp.client.process.fixture.NAME
import com.davils.kapi.mcp.client.process.fixture.PROGRAM
import com.davils.kapi.mcp.client.process.fixture.launcherOf
import com.davils.kapi.mcp.client.process.fixture.lined
import com.davils.kapi.mcp.client.process.fixture.program
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.kapi.mcp.core.remote.remoteServer
import com.davils.kapi.runtime.core.security.Secret
import com.davils.knot.environment.environment
import com.davils.knot.process.ProcessViolationCodes
import com.davils.knot.testing.ScriptedLauncher
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.time.Duration

private const val TOKEN: String = "TOKEN"

private const val KEY: String = "notes-key"

private const val HOME: String = "HOME"

private const val MODE: String = "MODE"

private val secret: RemoteEndpoint.Process = RemoteEndpoint.Process(
    executable = PROGRAM,
    arguments = listOf("--root", "/srv notes"),
    variables = mapOf(MODE to "quiet"),
    secretVariables = mapOf(TOKEN to KEY),
    workingDirectory = "/srv",
)

private fun codesOf(
    endpoint: RemoteEndpoint = program,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    configure: ProcessLineSettingsBuilder.() -> Unit = {},
): List<ViolationCode> {
    val server = remoteServer(NAME) { this.endpoint = endpoint }
    val failure = shouldThrow<ValidationException> {
        connection(
            launcher = ScriptedLauncher(),
            scope = CoroutineScope(dispatcher),
            server = server,
            line = configure,
        )
    }
    return failure.report.violations.map { violation -> violation.code }
}

class CommandTest : FunSpec({
    test("a program gets its arguments and only the variables it was given") {
        val launcher = launcherOf { 0 }
        val configure: ProcessLineSettingsBuilder.() -> Unit = {
            environment = environment {
                variable(name = HOME, value = "/home/notes")
                variable(name = MODE, value = "loud")
            }
            secrets = SecretSource { name -> Secret("value of $name") }
        }
        lined(launcher, endpoint = secret, configure = configure) { line -> line.open(Heard()).shouldBeNull() }

        val command = launcher.commands.single()
        command.executable shouldBe PROGRAM
        command.arguments shouldBe listOf("--root", "/srv notes")
        command.workingDirectory shouldBe "/srv"
        command.environment.names shouldBe setOf(HOME, MODE, TOKEN)
        command.environment.variable(MODE) shouldBe "quiet"
        command.environment.variable(TOKEN) shouldBe "value of $KEY"
    }

    test("a program without its secret is not started") {
        val sources = listOf(SecretSource { null }, SecretSource { error("locked") })
        sources.forEach { source ->
            val launcher = launcherOf { 0 }
            lined(launcher, endpoint = secret, configure = { secrets = source }) { line ->
                line.open(Heard()).shouldBeInstanceOf<RemoteFailure.SecretMissing>().name shouldBe KEY
            }
            launcher.commands.shouldBeEmpty()
        }
    }

    test("settings that cannot work are refused") {
        val site = RemoteEndpoint.Http("https://mcp.example.com/mcp")
        codesOf(site) shouldBe listOf(ProcessLineViolationCodes.NO_PROGRAM)
        codesOf(RemoteEndpoint.Process(NAME)) shouldBe listOf(ProcessLineViolationCodes.PATH_NOT_ABSOLUTE)
        codesOf(secret) shouldBe listOf(ProcessLineViolationCodes.SECRETS_MISSING)
        codesOf(RemoteEndpoint.Process("bin/notes")) shouldBe listOf(ProcessViolationCodes.INVALID_EXECUTABLE)
        val changes = listOf<ProcessLineSettingsBuilder.() -> Unit>(
            { lifetime = Duration.ZERO },
            { exitGrace = Duration.ZERO },
            { startPeriod = Duration.ZERO },
            { maxStarts = 0 },
            { maxMessageBytes = 0 },
            { maxLogLines = -1 },
            { maxLogLength = 0 },
            { maxLogLength = Int.MAX_VALUE },
        )
        changes.forEach { change -> codesOf(configure = change).size shouldBe 1 }
    }

    test("a program may be looked up where the application allows it") {
        val launcher = launcherOf { 0 }
        lined(launcher, endpoint = RemoteEndpoint.Process(NAME), configure = { isSearched = true }) { line ->
            line.open(Heard()).shouldBeNull()
            line.toString() shouldContain "isSearched=true"
        }
        launcher.commands.single().executable shouldBe NAME
    }
})
