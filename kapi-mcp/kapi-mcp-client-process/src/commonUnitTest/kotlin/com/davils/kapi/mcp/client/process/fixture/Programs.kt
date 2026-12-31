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

import com.davils.kapi.mcp.client.ServerLine
import com.davils.kapi.mcp.client.process.ProcessLineSettingsBuilder
import com.davils.kapi.mcp.client.process.processLine
import com.davils.kapi.mcp.core.remote.RemoteEndpoint
import com.davils.knot.process.ProcessLauncher
import com.davils.knot.testing.ScriptedConversation
import com.davils.knot.testing.ScriptedLauncher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.io.bytestring.ByteString
import kotlinx.io.bytestring.decodeToString
import kotlinx.io.bytestring.encodeToByteString

internal const val PROGRAM: String = "/opt/notes"

internal const val NAME: String = "notes"

internal val program: RemoteEndpoint.Process = RemoteEndpoint.Process(PROGRAM)

internal fun launcherOf(behaviour: suspend ScriptedConversation.() -> Int): ScriptedLauncher {
    val launcher = ScriptedLauncher()
    launcher.onOpen(NAME, behaviour = behaviour)
    return launcher
}

internal suspend fun lined(
    launcher: ProcessLauncher,
    endpoint: RemoteEndpoint.Process = program,
    configure: ProcessLineSettingsBuilder.() -> Unit = {},
    block: suspend (ServerLine) -> Unit,
) {
    scoped { scope ->
        val line = processLine(launcher = launcher, scope = scope, program = endpoint, configure = configure)
        block(line)
        line.close()
    }
}

internal suspend fun scoped(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    block: suspend (CoroutineScope) -> Unit,
) {
    val scope = CoroutineScope(dispatcher + Job())
    try {
        block(scope)
    } finally {
        scope.cancel()
    }
}

internal suspend fun ScriptedConversation.say(text: String) {
    write(text.encodeToByteString())
}

internal suspend fun ScriptedConversation.readAll() {
    input.collect { _ -> }
}

internal suspend fun ScriptedConversation.echo() {
    input.collect { bytes -> write(bytes) }
}

internal fun ByteString.text(): String = decodeToString()
